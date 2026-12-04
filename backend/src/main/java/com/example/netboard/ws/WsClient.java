package com.example.netboard.ws;

import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.time.Instant;
import java.util.TreeMap;

/**
 * One WebSocket connection. Sends are serialized per client; outgoing sequenced events are kept
 * contiguous (buffer + drain) so a fast client never observes a gap caused by concurrent HTTP
 * threads publishing out of order.
 */
public final class WsClient {

    private final WebSocketSession session;
    private volatile String nickname;
    private volatile String role;
    private volatile boolean authenticated;
    private final Instant connectedAt = Instant.now();

    private long lastSentSeq = 0;
    private final TreeMap<Long, BoardEvent> pending = new TreeMap<>();
    private Instant firstPendingAt;

    WsClient(WebSocketSession session) {
        this.session = session;
    }

    /** Wraps the raw session so concurrent broadcasts cannot interleave frames. */
    static WsClient wrap(WebSocketSession raw) {
        return new WsClient(new ConcurrentWebSocketSessionDecorator(raw, 5_000, 128 * 1024));
    }

    public WebSocketSession session() {
        return session;
    }

    public String sessionId() {
        return session.getId();
    }

    public String nickname() {
        return nickname;
    }

    public String role() {
        return role;
    }

    public void authenticate(String nickname, String role) {
        this.nickname = nickname;
        this.role = role;
        this.authenticated = true;
    }

    /**
     * Primes the sequencer with the board sequence the client already has from its snapshot.
     * Without this, the first event after login looks like a gap because lastSentSeq starts at 0.
     */
    synchronized void synchronizeSequence(long boardSeq) {
        this.lastSentSeq = Math.max(this.lastSentSeq, boardSeq);
    }

    public boolean isAuthenticated() {
        return authenticated;
    }

    public Instant connectedAt() {
        return connectedAt;
    }

    public boolean isOpen() {
        return session.isOpen();
    }

    synchronized long lastSentSeq() {
        return lastSentSeq;
    }

    /**
     * Queue a sequenced event. Returns an event that must be sent immediately, or null when it was
     * buffered/duplicate. Draining is handled by {@link #drain(EventSink)}.
     */
    synchronized BoardEvent enqueue(BoardEvent event) {
        long seq = event.boardSeq() == null ? 0 : event.boardSeq();
        if (seq <= lastSentSeq) {
            return null;
        }
        if (seq == lastSentSeq + 1) {
            return event;
        }
        pending.putIfAbsent(seq, event);
        if (firstPendingAt == null) {
            firstPendingAt = Instant.now();
        }
        return null;
    }

    synchronized BoardEvent nextContiguous() {
        if (pending.isEmpty()) {
            firstPendingAt = null;
            return null;
        }
        Long next = pending.firstKey();
        if (next == lastSentSeq + 1) {
            BoardEvent event = pending.pollFirstEntry().getValue();
            if (pending.isEmpty()) {
                firstPendingAt = null;
            }
            return event;
        }
        return null;
    }

    synchronized void markSent(BoardEvent event) {
        if (event.boardSeq() != null) {
            lastSentSeq = Math.max(lastSentSeq, event.boardSeq());
        }
    }

    synchronized boolean hasStalledBuffer() {
        return !pending.isEmpty() && firstPendingAt != null;
    }

    synchronized boolean bufferStalledFor(long millis) {
        return firstPendingAt != null && Instant.now().toEpochMilli() - firstPendingAt.toEpochMilli() >= millis;
    }

    synchronized long expectedNextSeq() {
        return lastSentSeq + 1;
    }

    synchronized void clearPending() {
        pending.clear();
        firstPendingAt = null;
    }

    @FunctionalInterface
    interface EventSink {
        void send(BoardEvent event) throws Exception;
    }
}