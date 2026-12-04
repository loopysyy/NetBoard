package com.example.netboard.dto;

import java.time.Instant;
import java.util.List;

public record ActivityResponse(List<ActivityItem> events) {

    public record ActivityItem(Long id, String type, String taskId, String taskTitle, String actor,
                               String actorRole, long boardSeq, Instant createdAt) {
    }
}