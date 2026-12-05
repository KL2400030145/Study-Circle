package com.studycircle.security;

import io.jsonwebtoken.JwtException;
import com.studycircle.repo.GroupMemberRepository;
import com.studycircle.repo.ConnectionRequestRepository;
import com.studycircle.repo.PrivateConversationRepository;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {
    private static final Pattern GROUP_DESTINATION = Pattern.compile("^/topic/groups/(\\d+)$");
    private static final Pattern PRIVATE_DESTINATION = Pattern.compile("^/topic/private/(\\d+)$");
    private static final Pattern CONNECTION_DESTINATION = Pattern.compile("^/topic/connections/([^/]+)$");

    private final JwtService jwtService;
    private final GroupMemberRepository groupMembers;
    private final PrivateConversationRepository conversations;
    private final ConnectionRequestRepository connections;

    public WebSocketAuthInterceptor(
            JwtService jwtService,
            GroupMemberRepository groupMembers,
            PrivateConversationRepository conversations,
            ConnectionRequestRepository connections) {
        this.jwtService = jwtService;
        this.groupMembers = groupMembers;
        this.conversations = conversations;
        this.connections = connections;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (accessor.getCommand() == StompCommand.CONNECT) {
            authenticate(accessor);
        } else if (accessor.getCommand() == StompCommand.SUBSCRIBE) {
            authorizeSubscription(accessor);
        } else if (accessor.getCommand() == StompCommand.SEND) {
            throw new AccessDeniedException("Send messages through the authenticated REST API");
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ") || header.length() <= 7) {
            throw new AccessDeniedException("A valid bearer token is required");
        }

        String email;
        try {
            email = jwtService.subject(header.substring(7));
        } catch (JwtException | IllegalArgumentException exception) {
            throw new AccessDeniedException("Invalid or expired bearer token", exception);
        }
        if (email == null || email.isBlank()) {
            throw new AccessDeniedException("Invalid or expired bearer token");
        }
        accessor.setUser(new UsernamePasswordAuthenticationToken(
                email, null, AuthorityUtils.createAuthorityList("ROLE_USER")));
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        if (principal == null) {
            throw new AccessDeniedException("Authentication is required");
        }

        String destination = accessor.getDestination();
        Matcher groupMatch = destination == null ? null : GROUP_DESTINATION.matcher(destination);
        if (groupMatch != null && groupMatch.matches()) {
            Long groupId = Long.valueOf(groupMatch.group(1));
            if (groupMembers.existsByGroupIdAndEmail(groupId, principal.getName())) {
                return;
            }
            throw new AccessDeniedException("Group membership is required");
        }

        Matcher privateMatch = destination == null ? null : PRIVATE_DESTINATION.matcher(destination);
        if (privateMatch != null && privateMatch.matches()) {
            Long conversationId = Long.valueOf(privateMatch.group(1));
            boolean authorized = conversations.findById(conversationId)
                    .filter(conversation -> conversation.participantOne != null
                            && conversation.participantTwo != null
                            && (Objects.equals(conversation.participantOne, principal.getName())
                                    || Objects.equals(conversation.participantTwo, principal.getName()))
                            && (connections.findBySenderEmailAndReceiverEmailAndStatus(
                                            conversation.participantOne, conversation.participantTwo, "ACCEPTED").isPresent()
                                    || connections.findBySenderEmailAndReceiverEmailAndStatus(
                                            conversation.participantTwo, conversation.participantOne, "ACCEPTED").isPresent()))
                    .isPresent();
            if (authorized) {
                return;
            }
            throw new AccessDeniedException("Conversation access is restricted to its participants");
        }

        Matcher connectionMatch = destination == null ? null : CONNECTION_DESTINATION.matcher(destination);
        if (connectionMatch != null && connectionMatch.matches()) {
            if (connectionMatch.group(1).equals(principal.getName())) {
                return;
            }
            throw new AccessDeniedException("Connection updates are restricted to their recipient");
        }

        throw new AccessDeniedException("Subscription is not allowed");
    }
}
