package com.leaguenex.common.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@ExtendWith(MockitoExtension.class)
class WebSocketAuthChannelInterceptorTest {

    @Mock
    private WebSocketAuthorizationService authorizationService;

    @Mock
    private MessageChannel channel;

    private WebSocketAuthChannelInterceptor interceptor;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        interceptor = new WebSocketAuthChannelInterceptor(authorizationService);
        auth = new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(),
                null,
                List.of(new SimpleGrantedAuthority("LEAGUE_READ"), new SimpleGrantedAuthority("MATCH_OPERATE"))
        );
    }

    @Test
    void connectWithBearerHeaderAuthenticatesSession() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.addNativeHeader("Authorization", "Bearer valid.jwt.token");
        when(authorizationService.authenticateJwt("valid.jwt.token")).thenReturn(auth);

        Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        interceptor.preSend(msg, channel);

        assertThat(accessor.getUser()).isEqualTo(auth);
    }

    @Test
    void connectWithoutJwtThrowsAccessDenied() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        when(authorizationService.authenticateJwt(null)).thenThrow(new AccessDeniedException("Missing JWT"));

        Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(msg, channel))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void subscribeToMatchTopicChecksMatchReadAccess() {
        UUID matchId = UUID.randomUUID();
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(auth);
        accessor.setDestination("/topic/matches/" + matchId);

        Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        interceptor.preSend(msg, channel);

        verify(authorizationService).requireMatchReadAccess(auth, matchId);
    }

    @Test
    void subscribeToUserQueuesAllowedForAuthenticatedUser() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(auth);
        accessor.setDestination("/user/queue/notifications");

        Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThat(interceptor.preSend(msg, channel)).isNotNull();
    }

    @Test
    void subscribeToUnknownTopicDenied() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(auth);
        accessor.setDestination("/topic/internal/secrets");

        Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(msg, channel))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void sendToMatchEventsDeniedWithoutMatchOperate() {
        UUID matchId = UUID.randomUUID();
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put(WebSocketJwtHandshakeInterceptor.WS_AUTH_ATTR, auth);
        accessor.setSessionAttributes(attrs);
        accessor.setDestination("/app/matches/" + matchId + "/events");
        doThrow(new AccessDeniedException("Missing MATCH_OPERATE"))
                .when(authorizationService).requireMatchOperateAccess(auth, matchId);

        Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(msg, channel))
                .isInstanceOf(AccessDeniedException.class);
    }
}
