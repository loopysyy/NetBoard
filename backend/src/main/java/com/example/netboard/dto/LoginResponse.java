package com.example.netboard.dto;

public record LoginResponse(String token, long expiresInSeconds, UserPublic user) {
}