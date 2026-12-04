package com.example.netboard.dto;

import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;

import java.time.Instant;

/**
 * Account projection safe for public consumption. Password hashes are never part of this type.
 */
public record UserPublic(
        String id,
        String username,
        String nickname,
        String email,
        String phone,
        String department,
        UserRole role,
        UserStatus status,
        String bio,
        Instant createdAt,
        Instant lastLoginAt,
        Instant approvedAt
) {
}