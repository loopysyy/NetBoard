package com.example.netboard.security;

import com.example.netboard.config.AppProperties;
import com.example.netboard.exception.ApiErrors;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory bearer sessions. The board is a single-instance LAN app, so sessions deliberately do
 * not survive a restart; clients simply log in again. Tokens are 256-bit random values and are
 * compared by hash.
 */
@Service
public class SessionService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final ConcurrentHashMap<String, SessionInfo> sessions = new ConcurrentHashMap<>();
    private final AppProperties properties;

    public SessionService(AppProperties properties) {
        this.properties = properties;
    }

    public SessionInfo create(String userId, String username, String nickname, String role) {
        Instant now = Instant.now();
        purgeExpired(now);
        if (sessions.size() >= properties.getMaxSessions()) {
            throw ApiErrors.sessionLimitReached(properties.getMaxSessions());
        }
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = ENCODER.encodeToString(raw);
        SessionInfo info = new SessionInfo(token, userId, username, nickname, role,
                now, now.plusSeconds(properties.getSessionTtlSeconds()));
        sessions.put(hash(token), info);
        return info;
    }

    public Optional<SessionInfo> authenticate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String key = hash(token);
        SessionInfo info = sessions.get(key);
        if (info == null) {
            return Optional.empty();
        }
        if (info.isExpired(Instant.now())) {
            sessions.remove(key);
            return Optional.empty();
        }
        return Optional.of(info);
    }

    public void revoke(String token) {
        if (token != null && !token.isBlank()) {
            sessions.remove(hash(token));
        }
    }

    /** Used when an account is disabled, rejected or its role changes. */
    public void revokeAllForUser(String userId) {
        if (userId == null) {
            return;
        }
        sessions.entrySet().removeIf(entry -> userId.equals(entry.getValue().userId()));
    }

    /** Keeps the current session but revokes every other session of the same account. */
    public void revokeOtherSessions(String userId, String keepToken) {
        if (userId == null) {
            return;
        }
        String keepKey = keepToken == null || keepToken.isBlank() ? null : hash(keepToken);
        sessions.entrySet().removeIf(entry -> userId.equals(entry.getValue().userId())
                && !hash(entry.getValue().token()).equals(keepKey));
    }

    /** Profile nickname changes are reflected in live presence without forcing a re-login. */
    public void updateNicknameForUser(String userId, String nickname) {
        if (userId == null || nickname == null) {
            return;
        }
        sessions.replaceAll((key, session) -> userId.equals(session.userId())
                ? new SessionInfo(session.token(), session.userId(), session.username(), nickname,
                session.role(), session.issuedAt(), session.expiresAt())
                : session);
    }

    public boolean isOnline(String userId) {
        if (userId == null) {
            return false;
        }
        purgeExpired(Instant.now());
        return sessions.values().stream().anyMatch(session -> userId.equals(session.userId()));
    }

    public int activeSessionCount() {
        purgeExpired(Instant.now());
        return sessions.size();
    }

    public long expiresInSeconds() {
        return properties.getSessionTtlSeconds();
    }

    public boolean joinCodeMatches(String candidate) {
        if (candidate == null) {
            return false;
        }
        byte[] expected = properties.getJoinCode().getBytes(StandardCharsets.UTF_8);
        byte[] actual = candidate.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    @Scheduled(fixedDelay = 60_000)
    public void purgeExpiredSessions() {
        purgeExpired(Instant.now());
    }

    private void purgeExpired(Instant now) {
        sessions.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
    }

    public List<SessionInfo> activeSessions() {
        purgeExpired(Instant.now());
        return sessions.values().stream()
                .sorted(Comparator.comparing(SessionInfo::issuedAt))
                .toList();
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return ENCODER.encodeToString(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}