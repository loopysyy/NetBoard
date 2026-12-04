package com.example.netboard.dto;

import java.time.Instant;

/** Admin audit entry (same shape as the activity entry plus task title/actor role). */
public record AuditItem(Long id, String type, String taskId, String taskTitle, String actor,
                        String actorRole, long boardSeq, Instant createdAt) {
}