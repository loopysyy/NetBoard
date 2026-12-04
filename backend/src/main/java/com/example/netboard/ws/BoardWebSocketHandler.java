package com.example.netboard.ws;

import com.example.netboard.config.AppProperties;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.security.SessionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Raw WebSocket endpoint at /ws.
 *
 * <p>Protocol: the first client message must be {@code {"type":"AUTH","token":"..."}} within the
 * configured timeout, otherwise the server closes with 4401. After that the server pushes
 * TASK_CREATED / TASK_UPDATED / TASK_DELETED / PRESENCE / RESYNC_REQUIRED events and answers
 * PING with PONG. Malformed frames close the connection with 4400.</p>
 */
@Component
public class BoardWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(BoardWebSocketHandler.class);
    private static final CloseStatus UNAUTHORIZED = new CloseStatus(4401, "UNAUTHORIZED");
    private static final CloseStatus BAD_MESSAGE = new CloseStatus(4400, "BAD_MESSAGE");
    private static final CloseStatus TOO_MANY = new CloseStatus(1013, "TOO_MANY_CONNECTIONS");

    private final SessionService sessionService;
    private final BoardEventHub hub;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;
    private final ScheduledExecutorService authTimer = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "ws-auth-timeout");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, ScheduledFuture<?>> authTimeouts = new HashMap<>();

    public BoardWebSocketHandler(SessionService sessionService, BoardEventHub hub,
                                 ObjectMapper objectMapper, AppProperties properties) {
        this.sessionService = sessionService;
        this.hub = hub;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String origin = session.getHandshakeHeaders().getOrigin();
        if (origin != null && !properties.getAllowedOrigins().contains(origin)) {
            session.close(new CloseStatus(4403, "ORIGIN_NOT_ALLOWED"));
            return;
        }
        WsClient client = hub.register(session);
        if (client == null) {
            session.close(TOO_MANY);
            return;
        }
        ScheduledFuture<?> timeout = authTimer.schedule(() -> {
            WsClient current = hub.get(session.getId());
            if (current != null && !current.isAuthenticated()) {
                try {
                    session.close(UNAUTHORIZED);
                } catch (Exception ignored) {
                    // no-op
                }
                hub.unregister(session.getId());
            }
        }, properties.getWsAuthTimeoutSeconds(), TimeUnit.SECONDS);
        synchronized (authTimeouts) {
            authTimeouts.put(session.getId(), timeout);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        WsClient client = hub.get(session.getId());
        if (client == null) {
            session.close(UNAUTHORIZED);
            return;
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(message.getPayload());
        } catch (Exception e) {
            session.close(BAD_MESSAGE);
            return;
        }
        String type = root.path("type").asText("");
        if (!client.isAuthenticated()) {
            if (!"AUTH".equals(type)) {
                session.close(UNAUTHORIZED);
                return;
            }
            String token = root.path("token").asText(null);
            Optional<SessionInfo> info = sessionService.authenticate(token);
            if (info.isEmpty()) {
                session.close(UNAUTHORIZED);
                return;
            }
            long boardSeq = hub.currentBoardSeq();
            hub.authenticate(client, info.get().nickname(), info.get().role(), boardSeq);
            cancelAuthTimeout(session.getId());
            Map<String, Object> authOk = new HashMap<>();
            authOk.put("type", "AUTH_OK");
            authOk.put("eventId", java.util.UUID.randomUUID().toString());
            authOk.put("sentAt", Instant.now());
            Map<String, Object> authPayload = new HashMap<>();
            authPayload.put("nickname", info.get().nickname());
            authPayload.put("role", info.get().role());
            authPayload.put("boardSeq", boardSeq);
            authPayload.put("onlineCount", hub.authenticatedCount());
            authOk.put("payload", authPayload);
            hub.sendJson(client, authOk);
            hub.broadcastPresence();
            return;
        }

        switch (type) {
            case "PING" -> {
                Map<String, Object> pong = new HashMap<>();
                pong.put("type", "PONG");
                pong.put("eventId", java.util.UUID.randomUUID().toString());
                pong.put("sentAt", Instant.now());
                pong.put("payload", Map.of());
                hub.sendJson(client, pong);
            }
            case "AUTH" -> {
                // Already authenticated; ignore duplicate AUTH.
            }
            default -> log.debug("Ignoring unsupported WS message type '{}' from {}", type, session.getId());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        cancelAuthTimeout(session.getId());
        hub.unregister(session.getId());
        hub.broadcastPresence();
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("WS transport error for {}: {}", session.getId(), exception.getMessage());
        cancelAuthTimeout(session.getId());
        hub.unregister(session.getId());
        try {
            session.close(CloseStatus.SERVER_ERROR);
        } catch (Exception ignored) {
            // no-op
        }
    }

    private void cancelAuthTimeout(String sessionId) {
        synchronized (authTimeouts) {
            ScheduledFuture<?> future = authTimeouts.remove(sessionId);
            if (future != null) {
                future.cancel(false);
            }
        }
    }
}