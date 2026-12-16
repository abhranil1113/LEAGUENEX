package com.leaguenex.common.websocket;

import com.leaguenex.match.application.MatchService;
import com.leaguenex.match.dto.MatchDtos.CreateMatchEventRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.security.Principal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

@Controller
public class MatchWebSocketController {

    private final MatchService matchService;
    private final WebSocketAuthorizationService authorizationService;

    public MatchWebSocketController(
            MatchService matchService,
            WebSocketAuthorizationService authorizationService
    ) {
        this.matchService = matchService;
        this.authorizationService = authorizationService;
    }

    public record LiveMatchEventMessage(
            @NotBlank String eventType,
            String periodLabel,
            @Min(0) Integer elapsedSeconds,
            UUID teamId,
            UUID athleteId,
            UUID relatedAthleteId,
            String eventData,
            String idempotencyKey
    ) {}

    public record HeartbeatAck(
            UUID matchId,
            String status,
            Instant timestamp
    ) {}

    @MessageMapping("/matches/{matchId}/events")
    public void appendMatchEvent(
            @DestinationVariable UUID matchId,
            @Valid @Payload LiveMatchEventMessage payload,
            @Header(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            Principal principal
    ) {
        Authentication auth = requireAuthentication(principal);
        authorizationService.requireMatchOperateAccess(auth, matchId);
        String idempotencyKey = headerIdempotencyKey != null && !headerIdempotencyKey.isBlank()
                ? headerIdempotencyKey
                : payload.idempotencyKey();
        CreateMatchEventRequest request = new CreateMatchEventRequest(
                payload.eventType(),
                payload.periodLabel(),
                payload.elapsedSeconds(),
                payload.teamId(),
                payload.athleteId(),
                payload.relatedAthleteId(),
                payload.eventData()
        );
        matchService.recordEvent(auth, matchId, request, idempotencyKey);
    }

    @MessageMapping("/matches/{matchId}/ping")
    @SendToUser("/queue/pong")
    public HeartbeatAck pingMatch(
            @DestinationVariable UUID matchId,
            Principal principal
    ) {
        Authentication auth = requireAuthentication(principal);
        authorizationService.requireMatchOperateAccess(auth, matchId);
        return new HeartbeatAck(matchId, "ALIVE", Instant.now());
    }

    @MessageExceptionHandler
    @SendToUser("/queue/errors")
    public Map<String, Object> handleWebSocketException(Exception ex) {
        String message = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : "WebSocket request failed";
        return Map.of(
                "error", ex.getClass().getSimpleName(),
                "message", message,
                "timestamp", Instant.now()
        );
    }

    private Authentication requireAuthentication(Principal principal) {
        if (principal instanceof Authentication auth && auth.isAuthenticated()) {
            return auth;
        }
        throw new AccessDeniedException("Authenticated WebSocket session is required");
    }
}
