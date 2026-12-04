package com.example.netboard.service;

import com.example.netboard.domain.TaskEntity;
import com.example.netboard.dto.TaskResponse;

public final class TaskMapper {

    private TaskMapper() {
    }

    public static TaskResponse toResponse(TaskEntity task) {
        return toResponse(task, 0);
    }

    public static TaskResponse toResponse(TaskEntity task, long commentCount) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getPriority(),
                task.getAssignee(),
                task.getAssigneeUserId(),
                task.getDueDate(),
                task.getProgress(),
                TagsCodec.parse(task.getTags()),
                commentCount,
                task.getVersion(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getUpdatedBy());
    }
}