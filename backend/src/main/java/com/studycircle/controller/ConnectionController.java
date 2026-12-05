package com.studycircle.controller;

import com.studycircle.model.AppNotification;
import com.studycircle.model.AppUser;
import com.studycircle.model.ConnectionRequest;
import com.studycircle.repo.ConnectionRequestRepository;
import com.studycircle.repo.NotificationRepository;
import com.studycircle.repo.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/connections")
public class ConnectionController {
    private final ConnectionRequestRepository requests;
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final SimpMessagingTemplate broker;

    public ConnectionController(
            ConnectionRequestRepository requests,
            NotificationRepository notifications,
            UserRepository users,
            SimpMessagingTemplate broker) {
        this.requests = requests;
        this.notifications = notifications;
        this.users = users;
        this.broker = broker;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Map<String, Object> all(Authentication authentication) {
        String email = currentEmail(authentication);
        List<Map<String, Object>> incoming = requests
                .findByReceiverEmailAndStatusOrderByCreatedAtDesc(email, "PENDING")
                .stream().map(this::requestView).toList();
        List<Map<String, Object>> pending = requests
                .findBySenderEmailAndStatusOrderByCreatedAtDesc(email, "PENDING")
                .stream().map(this::requestView).toList();

        Map<String, Map<String, Object>> connected = new LinkedHashMap<>();
        for (ConnectionRequest request : requests.findBySenderEmailOrReceiverEmailOrderByCreatedAtDesc(email, email)) {
            if (!"ACCEPTED".equals(request.status)) {
                continue;
            }

            String peerEmail = request.senderEmail.equals(email)
                    ? request.receiverEmail
                    : request.senderEmail;
            users.findByEmail(peerEmail).ifPresent(user ->
                    connected.putIfAbsent(peerEmail, connectionView(user, request)));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("incoming", incoming);
        result.put("pending", pending);
        result.put("connected", new ArrayList<>(connected.values()));
        return result;
    }

    @PostMapping("/{email}")
    @Transactional
    public Map<String, Object> send(@PathVariable String email, Authentication authentication) {
        String sender = currentEmail(authentication);
        String receiver = normalize(email);
        if (sender.equals(receiver)) {
            throw new IllegalArgumentException("You cannot send a connection request to yourself");
        }
        lockPair(sender, receiver);

        Optional<ConnectionRequest> sameDirection =
                requests.findBySenderEmailAndReceiverEmail(sender, receiver);
        Optional<ConnectionRequest> reverseDirection =
                requests.findBySenderEmailAndReceiverEmail(receiver, sender);

        if (sameDirection.filter(request -> "ACCEPTED".equals(request.status)).isPresent()
                || reverseDirection.filter(request -> "ACCEPTED".equals(request.status)).isPresent()) {
            throw conflict("You are already connected");
        }
        if (sameDirection.filter(request -> "PENDING".equals(request.status)).isPresent()) {
            throw conflict("Connection request is already pending");
        }
        if (reverseDirection.filter(request -> "PENDING".equals(request.status)).isPresent()) {
            throw conflict("This student has already sent you a request");
        }

        ConnectionRequest request = sameDirection.orElseGet(ConnectionRequest::new);
        request.senderEmail = sender;
        request.receiverEmail = receiver;
        request.status = "PENDING";
        request.createdAt = Instant.now();
        request.acceptedAt = null;
        request = requests.save(request);

        saveNotification(
                receiver,
                "A connection request from " + displayName(sender),
                "CONNECTION_REQUEST",
                "/connections");
        publishUpdates(sender, receiver);
        return requestView(request);
    }

    @PostMapping("/{id}/accept")
    @Transactional
    public Map<String, Object> accept(@PathVariable Long id, Authentication authentication) {
        String actor = currentEmail(authentication);
        ConnectionRequest request = lockRequest(id);
        if (!request.receiverEmail.equals(actor)) {
            throw new AccessDeniedException("Only the recipient can accept this request");
        }
        if (!"PENDING".equals(request.status)) {
            throw conflict("Only pending requests can be accepted");
        }
        if (requests.findBySenderEmailAndReceiverEmailAndStatus(
                request.receiverEmail, request.senderEmail, "ACCEPTED").isPresent()) {
            throw conflict("These students are already connected");
        }

        request.status = "ACCEPTED";
        request.acceptedAt = Instant.now();
        requests.save(request);
        saveNotification(
                request.senderEmail,
                displayName(request.receiverEmail) + " accepted your connection request",
                "CONNECTION_ACCEPTED",
                "/connections");
        publishUpdates(request.senderEmail, request.receiverEmail);
        return requestView(request);
    }

    @PostMapping("/{id}/reject")
    @Transactional
    public Map<String, String> reject(@PathVariable Long id, Authentication authentication) {
        String actor = currentEmail(authentication);
        ConnectionRequest request = lockRequest(id);
        if (!request.receiverEmail.equals(actor)) {
            throw new AccessDeniedException("Only the recipient can decline this request");
        }
        if (!"PENDING".equals(request.status)) {
            throw conflict("Only pending requests can be declined");
        }

        request.status = "DECLINED";
        requests.save(request);
        publishUpdates(request.senderEmail, request.receiverEmail);
        return Map.of("message", "Request declined");
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Map<String, String> cancelOrRemove(@PathVariable Long id, Authentication authentication) {
        String actor = currentEmail(authentication);
        ConnectionRequest request = lockRequest(id);

        if ("PENDING".equals(request.status)) {
            if (!request.senderEmail.equals(actor)) {
                throw new AccessDeniedException("Only the sender can cancel a pending request");
            }
            request.status = "CANCELLED";
        } else if ("ACCEPTED".equals(request.status)) {
            if (!request.senderEmail.equals(actor) && !request.receiverEmail.equals(actor)) {
                throw new AccessDeniedException("Only a connected student can remove this connection");
            }
            request.status = "REMOVED";
            String peer = request.senderEmail.equals(actor)
                    ? request.receiverEmail
                    : request.senderEmail;
            saveNotification(
                    peer,
                    displayName(actor) + " removed your connection",
                    "CONNECTION_REMOVED",
                    "/connections");
        } else {
            throw conflict("Only pending requests can be cancelled and accepted connections can be removed");
        }

        requests.save(request);
        publishUpdates(request.senderEmail, request.receiverEmail);
        return Map.of("message", "Connection status updated");
    }

    @GetMapping("/state/{email}")
    @Transactional(readOnly = true)
    public Map<String, String> state(@PathVariable String email, Authentication authentication) {
        String me = currentEmail(authentication);
        String peer = normalize(email);
        if (requests.findBySenderEmailAndReceiverEmailAndStatus(me, peer, "ACCEPTED").isPresent()
                || requests.findBySenderEmailAndReceiverEmailAndStatus(peer, me, "ACCEPTED").isPresent()) {
            return Map.of("state", "CONNECTED");
        }
        if (requests.findBySenderEmailAndReceiverEmail(me, peer)
                .filter(request -> "PENDING".equals(request.status)).isPresent()) {
            return Map.of("state", "PENDING");
        }
        if (requests.findBySenderEmailAndReceiverEmail(peer, me)
                .filter(request -> "PENDING".equals(request.status)).isPresent()) {
            return Map.of("state", "INCOMING");
        }
        return Map.of("state", "NONE");
    }

    private ConnectionRequest lockRequest(Long id) {
        ConnectionRequestRepository.Participants participants = requests.findParticipantsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
        lockPair(participants.getSenderEmail(), participants.getReceiverEmail());
        return requests.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
    }

    private void lockPair(String firstEmail, String secondEmail) {
        List<AppUser> lockedUsers = users.lockUsersByEmails(List.of(firstEmail, secondEmail));
        if (lockedUsers.size() != 2) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
    }

    private Map<String, Object> requestView(ConnectionRequest request) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", request.id);
        view.put("senderEmail", request.senderEmail);
        view.put("receiverEmail", request.receiverEmail);
        view.put("status", request.status);
        view.put("createdAt", request.createdAt);
        users.findByEmail(request.senderEmail).ifPresent(user -> addStudentFields(view, "sender", user));
        users.findByEmail(request.receiverEmail).ifPresent(user -> addStudentFields(view, "receiver", user));
        return view;
    }

    private Map<String, Object> connectionView(AppUser user, ConnectionRequest request) {
        Map<String, Object> view = studentFields(user);
        view.put("connectionRequestId", request.id);
        view.put("connectedAt", request.acceptedAt == null ? request.createdAt : request.acceptedAt);
        return view;
    }

    private void addStudentFields(Map<String, Object> target, String prefix, AppUser user) {
        target.put(prefix + "Name", user.name);
        target.put(prefix + "Email", user.email);
        target.put(prefix + "Course", valueOrEmpty(user.course));
        target.put(prefix + "Branch", valueOrEmpty(user.branch));
        target.put(prefix + "Year", user.year == null ? "" : user.year);
    }

    private Map<String, Object> studentFields(AppUser user) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", user.id);
        view.put("name", user.name);
        view.put("email", user.email);
        view.put("bio", valueOrEmpty(user.bio));
        view.put("interests", valueOrEmpty(user.interests));
        view.put("course", valueOrEmpty(user.course));
        view.put("branch", valueOrEmpty(user.branch));
        view.put("year", user.year == null ? "" : user.year);
        return view;
    }

    private void saveNotification(String recipient, String message, String type, String link) {
        AppNotification notification = new AppNotification();
        notification.recipientEmail = recipient;
        notification.message = message;
        notification.type = type;
        notification.link = link;
        notifications.save(notification);
    }

    private String displayName(String email) {
        return users.findByEmail(email).map(user -> user.name).orElse(email);
    }

    private void publishUpdates(String... emails) {
        List<String> recipients = Arrays.stream(emails).distinct().toList();
        Runnable publish = () -> recipients.forEach(email ->
                broker.convertAndSend("/topic/connections/" + email, Map.of("type", "CONNECTIONS_UPDATED")));
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publish.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publish.run();
            }
        });
    }

    private String currentEmail(Authentication authentication) {
        return normalize(authentication.getName());
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
