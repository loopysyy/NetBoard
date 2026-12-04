package com.example.netboard.ws;

import com.example.netboard.config.AppProperties;
import com.example.netboard.dto.TaskResponse;
import com.example.netboard.service.BoardSeqService;
import com.example.netboard.service.TaskMutationResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of authenticated WebSocket clients plus per-client sequencer and presence fan-out.
 * Events are only published by controllers after the DB transaction has committed.
 */
@Service
public class BoardEventHub {

    private static final Logger log = LoggerFactory.getLogger(BoardEventHub.class);
    private static final long GAP_TIMEOUT_MILLIS = 2_000;
    private static final CloseStatus RESYNC_CLOSE = new CloseStatus(4002, "RESYNC_REQUIRED");

    private final Map<String, WsClient> clients = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final AppProperties properties;
    private final BoardSeqService boardSeqService;

    public BoardEventHub(ObjectMapper objectMapper, AppProperties properties, BoardSeqService boardSeqService) {
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.boardSeqService = boardSeqService;
    }

    public WsClient register(WebSocketSession rawSession) {
        if (clients.size() >= properties.getMaxWsConnections()) {
            return null;
        }
        WsClient client = WsClient.wrap(rawSession);
        clients.put(rawSession.getId(), client);
        return client;
    }

    public WsClient get(String sessionId) {
        return clients.get(sessionId);
    }

    public void authenticate(WsClient client, String nickname, String role, long boardSeq) {
        client.authenticate(nickname, role);
        client.synchronizeSequence(boardSeq);
        log.debug("WS authenticated {} as {} ({}) at boardSeq {}", client.sessionId(), nickname, role, boardSeq);
    }

    public void unregister(String sessionId) {
        WsClient removed = clients.remove(sessionId);
        if (removed != null) {
            removed.clearPending();
        }
    }

    public long currentBoardSeq() {
        return boardSeqService.currentSequence();
    }

    public void publishTaskEvent(TaskMutationResult result) {
        BoardEvent event = switch (result.eventType()) {
            case "TASK_CREATED" -> BoardEvent.taskCreated(result.task(), result.boardSeq());
            case "TASK_UPDATED" -> BoardEvent.taskUpdated(result.task(), result.boardSeq());
            case "TASK_DELETED" -> BoardEvent.taskDeleted(result.taskId(), result.boardSeq());
            default -> throw new IllegalArgumentException("Unknown event type " + result.eventType());
        };
        for (WsClient client : clients.values()) {
            if (!client.isAuthenticated()) {
                continue;
            }
            BoardEvent immediate = client.enqueue(event);
            if (immediate != null) {
                try {
                    sendSequenced(client, immediate);
                } catch (Exception e) {
                    closeQuietly(client, CloseStatus.SERVER_ERROR);
                }
            }
        }
    }

    public void broadcastPresence() {
        List<PresencePayload.PresenceMember> members = presenceMembers();
        PresencePayload payload = new PresencePayload(members.size(), members);
        Map<String, Object> envelope = Map.of(
                "type", "PRESENCE",
                "eventId", java.util.UUID.randomUUID().toString(),
                "sentAt", Instant.now(),
                "payload", payload);
        String json;
        try {
            json = objectMapper.writeValueAsString(envelope);
        } catch (Exception e) {
            log.error("Failed to serialize presence", e);
            return;
        }
        for (WsClient client : clients.values()) {
            if (client.isAuthenticated() && client.isOpen()) {
                sendRaw(client, json);
            }
        }
    }

    public PresencePayload presence() {
        List<PresencePayload.PresenceMember> members = presenceMembers();
        return new PresencePayload(members.size(), members);
    }

    private List<PresencePayload.PresenceMember> presenceMembers() {
        return clients.values().stream()
                .filter(WsClient::isAuthenticated)
                .filter(WsClient::isOpen)
                .sorted(Comparator.comparing(WsClient::connectedAt))
                .map(client -> new PresencePayload.PresenceMember(client.nickname(), client.role(),
                        client.connectedAt()))
                .collect(ArrayList::new, (list, member) -> {
                    if (list.stream().noneMatch(existing -> existing.nickname().equals(member.nickname()))) {
                        list.add(member);
                    }
                }, ArrayList::addAll);
    }

    /** Sends ASCII board events, then any now-contiguous buffered events. */
    private void sendSequenced(WsClient client, BoardEvent event) throws Exception {
        sendBoardEvent(client, event);
        BoardEvent next;
        while ((next = client.nextContiguous()) != null) {
            sendBoardEvent(client, next);
        }
    }

    private void sendBoardEvent(WsClient client, BoardEvent event) throws Exception {
        String json = objectMapper.writeValueAsString(event);
        sendRaw(client, json);
        client.markSent(event);
    }

    private void sendRaw(WsClient client, String json) {
        try {
            synchronized (client) {
                if (client.isOpen()) {
                    client.session().sendMessage(new TextMessage(json));
                }
            }
        } catch (Exception e) {
            log.debug("WS send failed for {}, closing", client.sessionId());
            closeQuietly(client, CloseStatus.SERVER_ERROR);
        }
    }

    public void sendJson(WsClient client, Object envelope) {
        try {
            sendRaw(client, objectMapper.writeValueAsString(envelope));
        } catch (Exception e) {
            log.debug("WS envelope serialization failed", e);
        }
    }

    public void closeResync(WsClient client) {
        try {
            sendJson(client, BoardEvent.resyncRequired(client.expectedNextSeq()));
            client.clearPending();
            client.session().close(RESYNC_CLOSE);
        } catch (Exception ignored) {
            // already closing
        }
        unregister(client.sessionId());
    }

    @Scheduled(fixedDelay = 500)
    public void detectStalledBuffers() {
        for (WsClient client : clients.values()) {
            if (client.hasStalledBuffer() && client.bufferStalledFor(GAP_TIMEOUT_MILLIS)) {
                log.warn("WS {} has a boardSeq gap (expected {}), forcing resync",
                        client.sessionId(), client.expectedNextSeq());
                closeResync(client);
            }
        }
    }

    private void closeQuietly(WsClient client, CloseStatus status) {
        try {
            client.session().close(status);
        } catch (Exception ignored) {
            // no-op
        }
        unregister(client.sessionId());
    }

    public void shutdown() {
        for (WsClient client : clients.values()) {
            closeQuietly(client, CloseStatus.GOING_AWAY);
        }
    }

    public int authenticatedCount() {
        return (int) clients.values().stream().filter(WsClient::isAuthenticated).count();
    }
}