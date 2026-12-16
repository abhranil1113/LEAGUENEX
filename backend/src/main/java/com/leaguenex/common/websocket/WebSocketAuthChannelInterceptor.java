package com.leaguenex.common.websocket;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {

    private static final Pattern TOPIC_MATCH_PATTERN =
            Pattern.compile("^/topic/matches/([0-9a-fA-F-]{36})$");
    private static final Pattern TOPIC_STANDINGS_PATTERN =
            Pattern.compile("^/topic/competitions/([0-9a-fA-F-]{36})/standings$");
    private static final Pattern TOPIC_ANNOUNCEMENTS_PATTERN =
            Pattern.compile("^/topic/leagues/([0-9a-fA-F-]{36})/announcements$");
    private static final Pattern APP_MATCH_EVENTS_PATTERN =
            Pattern.compile("^/app/matches/([0-9a-fA-F-]{36})/events$");
    private static final Pattern APP_MATCH_PING_PATTERN =
            Pattern.compile("^/app/matches/([0-9a-fA-F-]{36})/ping$");

    private static final Set<String> ALLOWED_USER_QUEUES = Set.of(
            "/user/queue/notifications",
            "/user/queue/transfers",
            "/user/queue/pong",
            "/user/queue/errors"
    );

    private final WebSocketAuthorizationService authorizationService;

    public WebSocketAuthChannelInterceptor(WebSocketAuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            handleConnect(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            handleSubscribe(accessor);
        } else if (StompCommand.SEND.equals(command)) {
            handleSend(accessor);
        }
        return message;
    }

    private void handleConnect(StompHeaderAccessor accessor) {
        Authentication auth = resolveFromSession(accessor);
        if (auth == null) {
            String token = extractNativeToken(accessor);
            auth = authorizationService.authenticateJwt(token);
        }
        accessor.setUser(auth);
    }

    private void handleSubscribe(StompHeaderAccessor accessor) {
        Authentication auth = requireAuthentication(accessor);
        String destination = accessor.getDestination();
        if (destination == null || destination.isBlank()) {
            throw new AccessDeniedException("Missing STOMP subscription destination");
        }
        if (ALLOWED_USER_QUEUES.contains(destination)) {
            return;
        }

        Matcher matchMatcher = TOPIC_MATCH_PATTERN.matcher(destination);
        if (matchMatcher.matches()) {
            authorizationService.requireMatchReadAccess(auth, UUID.fromString(matchMatcher.group(1)));
            return;
        }

        Matcher standingsMatcher = TOPIC_STANDINGS_PATTERN.matcher(destination);
        if (standingsMatcher.matches()) {
            authorizationService.requireCompetitionReadAccess(auth, UUID.fromString(standingsMatcher.group(1)));
            return;
        }

        Matcher announcementMatcher = TOPIC_ANNOUNCEMENTS_PATTERN.matcher(destination);
        if (announcementMatcher.matches()) {
            authorizationService.requireLeagueReadAccess(auth, UUID.fromString(announcementMatcher.group(1)));
            return;
        }

        throw new AccessDeniedException("Subscription destination not allowed: " + destination);
    }

    private void handleSend(StompHeaderAccessor accessor) {
        Authentication auth = requireAuthentication(accessor);
        String destination = accessor.getDestination();
        if (destination == null || destination.isBlank()) {
            throw new AccessDeniedException("Missing STOMP send destination");
        }

        Matcher eventsMatcher = APP_MATCH_EVENTS_PATTERN.matcher(destination);
        if (eventsMatcher.matches()) {
            authorizationService.requireMatchOperateAccess(auth, UUID.fromString(eventsMatcher.group(1)));
            return;
        }

        Matcher pingMatcher = APP_MATCH_PING_PATTERN.matcher(destination);
        if (pingMatcher.matches()) {
            authorizationService.requireMatchOperateAccess(auth, UUID.fromString(pingMatcher.group(1)));
            return;
        }

        throw new AccessDeniedException("Send destination not allowed: " + destination);
    }

    private Authentication requireAuthentication(StompHeaderAccessor accessor) {
        if (accessor.getUser() instanceof Authentication auth && auth.isAuthenticated()) {
            return auth;
        }
        Authentication sessionAuth = resolveFromSession(accessor);
        if (sessionAuth != null && sessionAuth.isAuthenticated()) {
            accessor.setUser(sessionAuth);
            return sessionAuth;
        }
        throw new AccessDeniedException("Authenticated WebSocket session is required");
    }

    private Authentication resolveFromSession(StompHeaderAccessor accessor) {
        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs != null && attrs.get(WebSocketJwtHandshakeInterceptor.WS_AUTH_ATTR) instanceof Authentication auth) {
            return auth;
        }
        return null;
    }

    private String extractNativeToken(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        String tokenHeader = accessor.getFirstNativeHeader("token");
        if (tokenHeader != null && !tokenHeader.isBlank()) {
            return tokenHeader;
        }
        return null;
    }
}
