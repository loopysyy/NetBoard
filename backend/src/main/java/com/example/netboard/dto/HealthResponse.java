package com.example.netboard.dto;

import java.time.Instant;

public record HealthResponse(String status, String database, long boardSeq, Instant time) {
}