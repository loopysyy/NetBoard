package com.example.netboard.security;

import com.example.netboard.exception.ApiErrors;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dependency-free sliding-window limiter for the public authentication endpoints. Keys are
 * composed by the caller (client IP for registration, IP + lowercase username for login), so the
 * same limiter can protect several flows with independent windows.
 *
 * <p>Attempts are counted before any credential check, therefore failed attempts consume quota
 * (brute-force protection).</p>
 */
@Component
public class AuthRateLimiter {

    private static final long WINDOW_SECONDS = 60;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    /**
     * Records one attempt for {@code bucket} and throws {@code 429 RATE_LIMITED} when the attempt
     * count exceeds {@code maxAttempts} inside the current window.
     */
    public void check(String bucket, int maxAttempts, String message) {
        Instant now = Instant.now();
        Window window = windows.compute(bucket, (key, existing) -> {
            if (existing == null || !now.isBefore(existing.startedAt.plusSeconds(WINDOW_SECONDS))) {
                return new Window(now, 1);
            }
            existing.attempts++;
            return existing;
        });
        if (window.attempts > maxAttempts) {
            long retryAfter = Math.max(1,
                    window.startedAt.plusSeconds(WINDOW_SECONDS).getEpochSecond() - now.getEpochSecond());
            throw ApiErrors.rateLimited(message, retryAfter);
        }
    }

    @Scheduled(fixedDelay = 300_000)
    public void purgeExpired() {
        Instant cutoff = Instant.now().minusSeconds(WINDOW_SECONDS * 2);
        windows.entrySet().removeIf(entry -> entry.getValue().startedAt.isBefore(cutoff));
    }

    /** Test hook: forget every window so independent scenarios do not inherit each other's quota. */
    public void reset() {
        windows.clear();
    }

    private static final class Window {
        private final Instant startedAt;
        private int attempts;

        private Window(Instant startedAt, int attempts) {
            this.startedAt = startedAt;
            this.attempts = attempts;
        }
    }
}