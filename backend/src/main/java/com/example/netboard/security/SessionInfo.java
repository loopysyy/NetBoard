package com.example.netboard.security;

import java.time.Instant;

/**
 * Authenticated session. Carries the account identity and role so both the REST layer and the
 * WebSocket layer can authorize without touching the database on every request.
 */
public record SessionInfo(String token, String userId, String username, String nickname, String role,
                          Instant issuedAt, Instant expiresAt) {

    public static final String ROLE_ADMIN = "ADMIN";

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }
}