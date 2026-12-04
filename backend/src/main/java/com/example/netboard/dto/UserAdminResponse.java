package com.example.netboard.dto;

import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;

import java.time.Instant;

/**
 * Flattened UserPublic + admin-only counters, as required by the contract
 * ("UserAdmin = UserPublic + {taskCount, online}").
 */
public record UserAdminResponse(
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
        Instant approvedAt,
        long taskCount,
        boolean online
) {

    public static UserAdminResponse of(UserPublic user, long taskCount, boolean online) {
        return new UserAdminResponse(user.id(), user.username(), user.nickname(), user.email(),
                user.phone(), user.department(), user.role(), user.status(), user.bio(),
                user.createdAt(), user.lastLoginAt(), user.approvedAt(), taskCount, online);
    }
}