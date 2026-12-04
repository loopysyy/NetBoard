package com.example.netboard.service;

import com.example.netboard.domain.UserEntity;
import com.example.netboard.dto.UserPublic;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserPublic toPublic(UserEntity user) {
        return new UserPublic(user.getId(), user.getUsername(), user.getNickname(), user.getEmail(),
                user.getPhone(), user.getDepartment(), user.getRole(), user.getStatus(), user.getBio(),
                user.getCreatedAt(), user.getLastLoginAt(), user.getApprovedAt());
    }
}