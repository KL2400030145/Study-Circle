package com.studycircle;

import com.studycircle.repo.StudyGroupRepository;
import com.studycircle.repo.ConnectionRequestRepository;
import com.studycircle.repo.PrivateMessageRepository;
import com.studycircle.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:studycircle-test;DB_CLOSE_DELAY=-1",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.sql.init.mode=always",
                "spring.sql.init.schema-locations=classpath:legacy-schema.sql"
        })
class StudyCircleApplicationTests {
    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private StudyGroupRepository groups;

    @Autowired
    private ConnectionRequestRepository connectionRequests;

    @Autowired
    private PrivateMessageRepository privateMessages;

    @Test
    void legacySchemaMigratesAndGroupAndPrivateMessagingFlowWorks() {
        String legacyToken = jwtService.generate("legacy-a@study.test");
        ResponseEntity<Map> legacyProfile = request(
                HttpMethod.GET, "/api/auth/me", null, legacyToken, Map.class);
        assertThat(legacyProfile.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(legacyProfile.getBody()).containsEntry("profileVisible", false);
        assertThat(legacyProfile.getBody()).containsEntry("year", "");

        ResponseEntity<List> existingConversations = request(
                HttpMethod.GET, "/api/private/conversations", null, legacyToken, List.class);
        assertThat(existingConversations.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(existingConversations.getBody()).hasSize(1);
        Map<?, ?> existingConversation = (Map<?, ?>) existingConversations.getBody().get(0);
        assertThat(existingConversation.get("unreadCount")).isEqualTo(1);

        ResponseEntity<String> legacyHistory = request(
                HttpMethod.GET, "/api/private/conversations/1/messages", null, legacyToken, String.class);
        assertThat(legacyHistory.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(legacyHistory.getBody()).contains("Existing unread message");

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> studentA = register("a-" + suffix + "@study.test", "Student A");
        Map<String, Object> studentB = register("b-" + suffix + "@study.test", "Student B");
        Map<String, Object> outsider = register("out-" + suffix + "@study.test", "Outsider");
        String tokenA = (String) studentA.get("token");
        String tokenB = (String) studentB.get("token");
        String tokenOutsider = (String) outsider.get("token");
        String emailA = (String) studentA.get("email");
        String emailB = (String) studentB.get("email");

        ResponseEntity<List> studentSearch = request(
                HttpMethod.GET, "/api/students?q=" + emailB, null, tokenA, List.class);
        assertThat(studentSearch.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(studentSearch.getBody()).hasSize(1);
        assertThat(request(HttpMethod.GET, "/api/connections/state/" + emailB, null, tokenA, Map.class)
                .getBody()).containsEntry("state", "NONE");

        ResponseEntity<List> groupSearch = request(
                HttpMethod.GET, "/api/groups?q=Legacy", null, tokenA, List.class);
        assertThat(groupSearch.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(groupSearch.getBody()).hasSize(1);

        Map<String, Object> privateGroup = request(
                HttpMethod.POST,
                "/api/groups",
                Map.of("name", "Private circle", "subject", "Testing", "isPrivate", true),
                tokenA,
                Map.class).getBody();
        Long groupId = ((Number) Objects.requireNonNull(privateGroup).get("id")).longValue();
        String invitationToken = (String) privateGroup.get("invitationToken");

        assertThat(request(HttpMethod.GET, "/api/groups/" + groupId, null, tokenA, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(request(HttpMethod.GET, "/api/groups/1", null, tokenA, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> regenerated = request(
                HttpMethod.POST, "/api/groups/" + groupId + "/invite/regenerate", Map.of(), tokenA, Map.class)
                .getBody();
        String currentToken = (String) Objects.requireNonNull(regenerated).get("token");
        assertThat(currentToken).isNotEqualTo(invitationToken);
        assertThat(request(HttpMethod.GET, "/api/groups/invite/" + invitationToken, null, null, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(request(HttpMethod.GET, "/api/groups/invite/" + currentToken, null, null, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(request(HttpMethod.POST, "/api/groups/invite/" + currentToken + "/join", Map.of(), tokenB, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(request(HttpMethod.GET, "/api/groups/" + groupId, null, tokenB, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(request(HttpMethod.GET, "/api/groups/" + groupId, null, tokenOutsider, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<List> memberList = request(
                HttpMethod.GET, "/api/groups/" + groupId + "/members", null, tokenB, List.class);
        assertThat(memberList.getBody()).hasSize(2);
        groups.findById(groupId).ifPresent(group -> {
            group.invitationExpiresAt = Instant.now().minusSeconds(10);
            groups.save(group);
        });
        assertThat(request(HttpMethod.GET, "/api/groups/invite/" + currentToken, null, null, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> renewed = request(
                HttpMethod.POST, "/api/groups/" + groupId + "/invite/regenerate", Map.of(), tokenA, Map.class)
                .getBody();
        String revokedToken = (String) Objects.requireNonNull(renewed).get("token");
        request(HttpMethod.POST, "/api/groups/" + groupId + "/invite/revoke", Map.of(), tokenA, Map.class);
        assertThat(request(HttpMethod.GET, "/api/groups/invite/" + revokedToken, null, null, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        Map<String, Object> publicGroup = request(
                HttpMethod.POST, "/api/groups",
                Map.of("name", "Public circle", "subject", "Study", "isPrivate", false),
                tokenA, Map.class).getBody();
        Long publicGroupId = ((Number) Objects.requireNonNull(publicGroup).get("id")).longValue();
        request(HttpMethod.POST, "/api/groups/" + publicGroupId + "/join", Map.of(), tokenB, Map.class);
        request(HttpMethod.POST, "/api/groups/" + publicGroupId + "/join", Map.of(), tokenB, Map.class);
        request(HttpMethod.POST, "/api/groups/" + publicGroupId + "/members/" + emailB + "/role?role=ADMIN",
                Map.of(), tokenA, Map.class);
        ResponseEntity<Map> adminUpdate = request(HttpMethod.PUT, "/api/groups/" + publicGroupId,
                Map.of("description", "Updated by admin"), tokenB, Map.class);
        assertThat(adminUpdate.getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<Map> publicDetails = request(
                HttpMethod.GET, "/api/groups/" + publicGroupId, null, tokenA, Map.class);
        assertThat(((Number) Objects.requireNonNull(publicDetails.getBody()).get("memberCount")).longValue())
                .isEqualTo(2L);
        assertThat(request(HttpMethod.GET, "/api/groups/" + publicGroupId + "/members",
                null, tokenOutsider, String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        request(HttpMethod.POST, "/api/groups/" + groupId + "/messages", Map.of("content", "Group hello"), tokenA, Map.class);
        ResponseEntity<List<Map<String, Object>>> groupHistory = requestList(
                "/api/groups/" + groupId + "/messages", tokenB);
        assertThat(groupHistory.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(groupHistory.getBody()).hasSize(1);
        assertThat(groupHistory.getBody().get(0).get("content")).isEqualTo("Group hello");

        request(HttpMethod.POST, "/api/connections/" + emailB, Map.of(), tokenA, Map.class);
        assertThat(request(HttpMethod.GET, "/api/connections/state/" + emailB, null, tokenA, Map.class)
                .getBody()).containsEntry("state", "PENDING");
        ResponseEntity<Map> incoming = request(HttpMethod.GET, "/api/connections", null, tokenB, Map.class);
        Object incomingValue = Objects.requireNonNull(incoming.getBody()).get("incoming");
        List<?> incomingRequests = (List<?>) incomingValue;
        Long requestId = ((Number) ((Map<?, ?>) incomingRequests.get(0)).get("id")).longValue();
        request(HttpMethod.POST, "/api/connections/" + requestId + "/accept", Map.of(), tokenB, Map.class);
        assertThat(request(HttpMethod.GET, "/api/connections/state/" + emailB, null, tokenA, Map.class)
                .getBody()).containsEntry("state", "CONNECTED");

        Map<String, Object> conversation = request(
                HttpMethod.POST, "/api/private/conversations/" + emailB, Map.of(), tokenA, Map.class).getBody();
        Long conversationId = ((Number) Objects.requireNonNull(conversation).get("id")).longValue();
        Map<String, Object> sameConversation = request(
                HttpMethod.POST, "/api/private/conversations/" + emailB, Map.of(), tokenA, Map.class).getBody();
        assertThat(((Number) Objects.requireNonNull(sameConversation).get("id")).longValue()).isEqualTo(conversationId);
        ResponseEntity<List> conversationList = request(
                HttpMethod.GET, "/api/private/conversations", null, tokenB, List.class);
        assertThat(conversationList.getStatusCode()).isEqualTo(HttpStatus.OK);
        request(HttpMethod.POST, "/api/private/conversations/" + conversationId + "/messages",
                Map.of("content", "Private hello"), tokenA, Map.class);

        ResponseEntity<String> privateHistory = request(
                HttpMethod.GET, "/api/private/conversations/" + conversationId + "/messages",
                null, tokenB, String.class);
        assertThat(privateHistory.getStatusCode()).as(privateHistory.getBody()).isEqualTo(HttpStatus.OK);
        assertThat(privateHistory.getBody()).contains("Private hello");
        ResponseEntity<List> refreshedConversations = request(
                HttpMethod.GET, "/api/private/conversations", null, tokenB, List.class);
        Map<?, ?> refreshedConversation = (Map<?, ?>) Objects.requireNonNull(refreshedConversations.getBody()).get(0);
        assertThat(((Number) refreshedConversation.get("unreadCount")).longValue()).isZero();

        ResponseEntity<String> outsiderHistory = request(
                HttpMethod.GET, "/api/private/conversations/" + conversationId + "/messages",
                null, tokenOutsider, String.class);
        assertThat(outsiderHistory.getStatusCode().is4xxClientError()).isTrue();
        assertThat(emailA).isNotEqualTo(emailB);
    }

    @Test
    void studentSearchAndConnectionLifecycleRespectPrivacyAndOwnership() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> studentA = register("discover-a-" + suffix + "@study.test", "Discovery Student A " + suffix);
        Map<String, Object> studentB = register("discover-b-" + suffix + "@study.test", "Discovery Student B " + suffix);
        Map<String, Object> outsider = register("discover-out-" + suffix + "@study.test", "Discovery Outsider " + suffix);
        String emailA = (String) studentA.get("email");
        String emailB = (String) studentB.get("email");
        String tokenA = (String) studentA.get("token");
        String tokenB = (String) studentB.get("token");
        String tokenOutsider = (String) outsider.get("token");
        ResponseEntity<Map> registeredProfile = request(
                HttpMethod.GET, "/api/auth/me", null, tokenB, Map.class);
        assertThat(registeredProfile.getBody()).containsEntry("profileVisible", true);
        assertThat(request(HttpMethod.POST, "/api/auth/register",
                Map.of("name", "Duplicate", "email", emailB.toUpperCase(Locale.ROOT), "password", "password123"),
                null, Map.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<List> partialNameSearch = request(
                HttpMethod.GET, "/api/students?q=STUDENT",
                null, tokenA, List.class);
        assertThat(partialNameSearch.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(partialNameSearch.getBody()).hasSize(1);
        assertThat(((Map<?, ?>) Objects.requireNonNull(partialNameSearch.getBody()).get(0))
                .get("email")).isEqualTo(emailB);

        ResponseEntity<List> caseInsensitiveEmailSearch = request(
                HttpMethod.GET, "/api/students?q=" + emailB.toUpperCase(Locale.ROOT),
                null, tokenA, List.class);
        assertThat(caseInsensitiveEmailSearch.getBody()).hasSize(1);

        ResponseEntity<List> selfSearch = request(
                HttpMethod.GET, "/api/students?q=" + emailA,
                null, tokenA, List.class);
        assertThat(selfSearch.getBody()).isEmpty();

        ResponseEntity<List> legacyPrivateSearch = request(
                HttpMethod.GET, "/api/students?q=legacy-a%40study.test",
                null, tokenA, List.class);
        assertThat(legacyPrivateSearch.getBody()).isEmpty();

        request(HttpMethod.PUT, "/api/auth/profile", Map.of("profileVisible", false), tokenB, Map.class);
        assertThat(request(HttpMethod.GET, "/api/students?q=" + emailB, null, tokenA, List.class)
                .getBody()).isEmpty();
        assertThat(request(HttpMethod.GET, "/api/students/" + emailB, null, tokenA, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(request(HttpMethod.GET, "/api/students/" + emailB, null, tokenB, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        request(HttpMethod.PUT, "/api/auth/profile", Map.of("profileVisible", true), tokenB, Map.class);
        assertThat(request(HttpMethod.GET, "/api/students?q=" + emailB, null, tokenA, List.class)
                .getBody()).hasSize(1);

        ResponseEntity<Map> sent = request(
                HttpMethod.POST, "/api/connections/" + emailB, Map.of(), tokenA, Map.class);
        assertThat(sent.getStatusCode()).isEqualTo(HttpStatus.OK);
        Long requestId = ((Number) Objects.requireNonNull(sent.getBody()).get("id")).longValue();
        assertThat(request(HttpMethod.POST, "/api/connections/" + emailB, Map.of(), tokenA, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(request(HttpMethod.POST, "/api/connections/" + emailA, Map.of(), tokenB, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(request(HttpMethod.POST, "/api/connections/" + requestId + "/accept",
                Map.of(), tokenOutsider, Map.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(request(HttpMethod.DELETE, "/api/connections/" + requestId,
                null, tokenB, Map.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<List> requestNotifications = request(
                HttpMethod.GET, "/api/notifications", null, tokenB, List.class);
        assertThat(((List<?>) Objects.requireNonNull(requestNotifications.getBody())).stream()
                .map(item -> (Map<?, ?>) item)
                .filter(item -> "CONNECTION_REQUEST".equals(item.get("type")))).hasSize(1);
        Map<?, ?> requestNotification = ((List<?>) Objects.requireNonNull(requestNotifications.getBody()))
                .stream().map(item -> (Map<?, ?>) item)
                .filter(item -> "CONNECTION_REQUEST".equals(item.get("type")))
                .findFirst().orElseThrow();
        assertThat(requestNotification.get("message").toString())
                .contains("Discovery Student A " + suffix);
        assertThat(requestNotification.get("createdAt")).isNotNull();
        assertThat(requestNotification.get("read")).isEqualTo(false);
        Long notificationId = ((Number) requestNotification.get("id")).longValue();
        assertThat(request(HttpMethod.POST, "/api/notifications/" + notificationId + "/read",
                Map.of(), tokenA, Map.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        request(HttpMethod.POST, "/api/notifications/" + notificationId + "/read",
                Map.of(), tokenB, Map.class);
        assertThat(request(HttpMethod.GET, "/api/notifications/unread-count",
                null, tokenB, Map.class).getBody()).containsEntry("unreadCount", 0);

        ResponseEntity<Map> incoming = request(HttpMethod.GET, "/api/connections", null, tokenB, Map.class);
        List<?> incomingRequests = (List<?>) Objects.requireNonNull(incoming.getBody()).get("incoming");
        assertThat(incomingRequests).hasSize(1);
        assertThat(((Map<?, ?>) incomingRequests.get(0)).get("senderName"))
                .isEqualTo("Discovery Student A " + suffix);

        request(HttpMethod.POST, "/api/connections/" + requestId + "/reject", Map.of(), tokenB, Map.class);
        assertThat(connectionRequests.findById(requestId).orElseThrow().status).isEqualTo("DECLINED");
        ResponseEntity<Map> retried = request(
                HttpMethod.POST, "/api/connections/" + emailB, Map.of(), tokenA, Map.class);
        assertThat(((Number) Objects.requireNonNull(retried.getBody()).get("id")).longValue()).isEqualTo(requestId);
        request(HttpMethod.POST, "/api/connections/" + requestId + "/accept", Map.of(), tokenB, Map.class);
        assertThat(connectionRequests.findById(requestId).orElseThrow().status).isEqualTo("ACCEPTED");
        assertThat(request(HttpMethod.POST, "/api/connections/" + emailA, Map.of(), tokenB, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        ResponseEntity<List> acceptedNotifications = request(
                HttpMethod.GET, "/api/notifications", null, tokenA, List.class);
        assertThat(((List<?>) Objects.requireNonNull(acceptedNotifications.getBody()))
                .stream().map(item -> (Map<?, ?>) item)
                .anyMatch(item -> "CONNECTION_ACCEPTED".equals(item.get("type")))).isTrue();

        ResponseEntity<Map> connectionList = request(HttpMethod.GET, "/api/connections", null, tokenA, Map.class);
        List<?> connected = (List<?>) Objects.requireNonNull(connectionList.getBody()).get("connected");
        assertThat(connected).hasSize(1);
        assertThat(((Map<?, ?>) connected.get(0)).get("email")).isEqualTo(emailB);
        assertThat(((Map<?, ?>) connected.get(0)).get("connectedAt")).isNotNull();
        ResponseEntity<Map> reciprocalConnectionList =
                request(HttpMethod.GET, "/api/connections", null, tokenB, Map.class);
        assertThat((List<?>) Objects.requireNonNull(reciprocalConnectionList.getBody()).get("connected"))
                .hasSize(1);
        ResponseEntity<List> notificationList = request(
                HttpMethod.GET, "/api/notifications", null, tokenA, List.class);
        assertThat(notificationList.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(notificationList.getBody()).isNotEmpty();

        Map<String, Object> conversation = request(
                HttpMethod.POST, "/api/private/conversations/" + emailB, Map.of(), tokenA, Map.class).getBody();
        Long conversationId = ((Number) Objects.requireNonNull(conversation).get("id")).longValue();
        request(HttpMethod.POST, "/api/private/conversations/" + conversationId + "/messages",
                Map.of("content", "Message retained after disconnect"), tokenA, Map.class);

        assertThat(request(HttpMethod.DELETE, "/api/connections/" + requestId,
                null, tokenA, Map.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(connectionRequests.findById(requestId).orElseThrow().status).isEqualTo("REMOVED");
        assertThat((List<?>) Objects.requireNonNull(request(
                HttpMethod.GET, "/api/connections", null, tokenB, Map.class).getBody()).get("connected"))
                .isEmpty();
        assertThat(privateMessages.findTop100ByConversationIdOrderBySentAtAsc(conversationId)).hasSize(1);
        assertThat(request(HttpMethod.GET, "/api/private/conversations/" + conversationId + "/messages",
                null, tokenB, String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(request(HttpMethod.POST, "/api/private/conversations/" + conversationId + "/messages",
                Map.of("content", "Should not be delivered"), tokenA, String.class)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<List> removalNotifications = request(
                HttpMethod.GET, "/api/notifications", null, tokenB, List.class);
        assertThat(((List<?>) Objects.requireNonNull(removalNotifications.getBody()))
                .stream().map(item -> (Map<?, ?>) item)
                .anyMatch(item -> "CONNECTION_REMOVED".equals(item.get("type")))).isTrue();

        ResponseEntity<Map> pendingAgain = request(
                HttpMethod.POST, "/api/connections/" + emailB, Map.of(), tokenA, Map.class);
        assertThat(((Number) Objects.requireNonNull(pendingAgain.getBody()).get("id")).longValue())
                .isEqualTo(requestId);
        assertThat(request(HttpMethod.DELETE, "/api/connections/" + requestId,
                null, tokenA, Map.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(connectionRequests.findById(requestId).orElseThrow().status).isEqualTo("CANCELLED");

        Map<String, Object> concurrentA = register("concurrent-a-" + suffix + "@study.test", "Concurrent A " + suffix);
        Map<String, Object> concurrentB = register("concurrent-b-" + suffix + "@study.test", "Concurrent B " + suffix);
        String concurrentEmailB = (String) concurrentB.get("email");
        String concurrentTokenA = (String) concurrentA.get("token");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> sendRequest = () -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new TimeoutException("Concurrent request gate timed out");
                }
                return request(HttpMethod.POST, "/api/connections/" + concurrentEmailB,
                        Map.of(), concurrentTokenA, Map.class).getStatusCode().value();
            };
            Future<Integer> first = executor.submit(sendRequest);
            Future<Integer> second = executor.submit(sendRequest);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(HttpStatus.OK.value(), HttpStatus.CONFLICT.value());
        } finally {
            executor.shutdownNow();
        }
    }

    private Map<String, Object> register(String email, String name) {
        ResponseEntity<Map> response = request(HttpMethod.POST, "/api/auth/register",
                Map.of("name", name, "email", email, "password", "password123"), null, Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return Objects.requireNonNull(response.getBody());
    }

    private <T> ResponseEntity<T> request(
            HttpMethod method, String path, Object body, String token, Class<T> responseType) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) headers.setBearerAuth(token);
        return http.exchange(path, method, new HttpEntity<>(body, headers), responseType);
    }

    private ResponseEntity<List<Map<String, Object>>> requestList(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers),
                new ParameterizedTypeReference<>() {});
    }
}
