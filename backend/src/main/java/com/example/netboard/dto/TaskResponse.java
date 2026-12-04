package com.example.netboard.dto;

import com.example.netboard.domain.Priority;
import com.example.netboard.domain.TaskStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record TaskResponse(
        String id,
        String title,
        String description,
        TaskStatus status,
        Priority priority,
        String assignee,
        String assigneeUserId,
        LocalDate dueDate,
        int progress,
        List<String> tags,
        long commentCount,
        long version,
        Instant createdAt,
        Instant updatedAt,
        String updatedBy
) {
}