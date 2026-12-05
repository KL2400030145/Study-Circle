package com.studycircle.security;

import com.studycircle.model.PrivateConversation;
import com.studycircle.model.ConnectionRequest;
import com.studycircle.repo.ConnectionRequestRepository;
import com.studycircle.repo.GroupMemberRepository;
import com.studycircle.repo.PrivateConversationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class WebSocketAuthInterceptorTests {
    private JwtService jwtService;
    private GroupMemberRepository groupMembers;
    private PrivateConversationRepository conversations;
    private ConnectionRequestRepository connections;
    private WebSocketAuthInterceptor interceptor;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService("websocket-test-secret-0123456789-abcdef", 60_000L);
        groupMembers = mock(GroupMemberRepository.class);
        conversations = mock(PrivateConversationRepository.class);
        connections = mock(ConnectionRequestRepository.class);
        interceptor = new WebSocketAuthInterceptor(jwtService, groupMembers, conversations, connections);
    }

    @Test
    void connectRequiresAndSetsJwtPrincipal() {
        String token = jwtService.generate("member@study.test");
        assertThat(jwtService.subject(token)).isEqualTo("member@study.test");
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.addNativeHeader("Authorization", "Bearer " + token);
        accessor.setLeaveMutable(true);
        Message<byte[]> connectMessage = message(accessor);
        StompHeaderAccessor messageAccessor =
                MessageHeaderAccessor.getAccessor(connectMessage, StompHeaderAccessor.class);
        assertThat(messageAccessor).isNotNull();
        assertThat(messageAccessor.getFirstNativeHeader("Authorization")).isEqualTo("Bearer " + token);

        interceptor.preSend(connectMessage, new ExecutorSubscribableChannel());

        assertThat(accessor.getUser().getName()).isEqualTo("member@study.test");
    }

    @Test
    void groupSubscriptionRequiresMembership() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/groups/42");
        accessor.setUser(new UsernamePasswordAuthenticationToken("member@study.test", null));
        when(groupMembers.existsByGroupIdAndEmail(42L, "member@study.test")).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preSend(message(accessor), new ExecutorSubscribableChannel()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void groupSubscriptionAllowsMember() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/groups/42");
        accessor.setUser(new UsernamePasswordAuthenticationToken("member@study.test", null));
        when(groupMembers.existsByGroupIdAndEmail(42L, "member@study.test")).thenReturn(true);

        assertThat(interceptor.preSend(message(accessor), new ExecutorSubscribableChannel())).isNotNull();
    }

    @Test
    void privateSubscriptionRequiresParticipantAndAcceptedConnection() {
        PrivateConversation conversation = new PrivateConversation();
        conversation.participantOne = "a@study.test";
        conversation.participantTwo = "b@study.test";
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(connections.findBySenderEmailAndReceiverEmailAndStatus(
                "a@study.test", "b@study.test", "ACCEPTED")).thenReturn(Optional.empty());
        when(connections.findBySenderEmailAndReceiverEmailAndStatus(
                "b@study.test", "a@study.test", "ACCEPTED")).thenReturn(Optional.empty());
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/private/7");
        accessor.setUser(new UsernamePasswordAuthenticationToken("a@study.test", null));

        assertThatThrownBy(() -> interceptor.preSend(message(accessor), new ExecutorSubscribableChannel()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void privateSubscriptionAllowsConnectedParticipant() {
        PrivateConversation conversation = new PrivateConversation();
        conversation.participantOne = "a@study.test";
        conversation.participantTwo = "b@study.test";
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(connections.findBySenderEmailAndReceiverEmailAndStatus(
                "a@study.test", "b@study.test", "ACCEPTED")).thenReturn(Optional.of(new ConnectionRequest()));
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/private/7");
        accessor.setUser(new UsernamePasswordAuthenticationToken("a@study.test", null));

        assertThat(interceptor.preSend(message(accessor), new ExecutorSubscribableChannel())).isNotNull();
    }

    @Test
    void connectionUpdatesAreRestrictedToTheirRecipient() {
        StompHeaderAccessor ownSubscription = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        ownSubscription.setDestination("/topic/connections/member@study.test");
        ownSubscription.setUser(new UsernamePasswordAuthenticationToken("member@study.test", null));
        assertThat(interceptor.preSend(message(ownSubscription), new ExecutorSubscribableChannel())).isNotNull();

        StompHeaderAccessor otherSubscription = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        otherSubscription.setDestination("/topic/connections/other@study.test");
        otherSubscription.setUser(new UsernamePasswordAuthenticationToken("member@study.test", null));
        assertThatThrownBy(() -> interceptor.preSend(message(otherSubscription), new ExecutorSubscribableChannel()))
                .isInstanceOf(AccessDeniedException.class);
    }

    private Message<byte[]> message(StompHeaderAccessor accessor) {
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
