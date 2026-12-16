package com.leaguenex.common.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.leaguenex.common.websocket.MatchWebSocketController.HeartbeatAck;
import com.leaguenex.common.websocket.MatchWebSocketController.LiveMatchEventMessage;
import com.leaguenex.match.application.MatchService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@ExtendWith(MockitoExtension.class)
class MatchWebSocketControllerTest {

    @Mock
    private MatchService matchService;

    @Mock
    private WebSocketAuthorizationService authorizationService;

    private MatchWebSocketController controller;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        controller = new MatchWebSocketController(matchService, authorizationService);
        auth = new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(),
                null,
                List.of(new SimpleGrantedAuthority("MATCH_OPERATE"))
        );
    }

    @Test
    void appendMatchEventDelegatesToMatchServiceWithIdempotencyKey() {
        UUID matchId = UUID.randomUUID();
        LiveMatchEventMessage payload = new LiveMatchEventMessage(
                "GOAL", "1H", 600, UUID.randomUUID(), UUID.randomUUID(), null, "{\"minute\":10}", "ws-idem-1");

        controller.appendMatchEvent(matchId, payload, null, auth);

        verify(authorizationService).requireMatchOperateAccess(auth, matchId);
        verify(matchService).recordEvent(eq(auth), eq(matchId), any(), eq("ws-idem-1"));
    }

    @Test
    void pingMatchReturnsAliveAck() {
        UUID matchId = UUID.randomUUID();

        HeartbeatAck ack = controller.pingMatch(matchId, auth);

        verify(authorizationService).requireMatchOperateAccess(auth, matchId);
        assertThat(ack.matchId()).isEqualTo(matchId);
        assertThat(ack.status()).isEqualTo("ALIVE");
        assertThat(ack.timestamp()).isNotNull();
    }

    @Test
    void appendMatchEventRejectsNullPrincipal() {
        UUID matchId = UUID.randomUUID();
        LiveMatchEventMessage payload = new LiveMatchEventMessage(
                "GOAL", "1H", 600, null, null, null, null, null);

        assertThatThrownBy(() -> controller.appendMatchEvent(matchId, payload, null, null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void exceptionHandlerReturnsSanitizedErrorPayload() {
        Map<String, Object> error = controller.handleWebSocketException(new IllegalArgumentException("Bad payload"));
        assertThat(error.get("error")).isEqualTo("IllegalArgumentException");
        assertThat(error.get("message")).isEqualTo("Bad payload");
        assertThat(error.get("timestamp")).isNotNull();
    }
}
