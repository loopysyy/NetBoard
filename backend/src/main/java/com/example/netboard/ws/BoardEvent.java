package com.example.netboard.ws;

import com.example.netboard.dto.TaskResponse;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * WebSocket board event. {@code boardSeq} is present for sequenced task events and is the value
 * clients use to detect gaps; presence events omit it.
 */
public record BoardEvent(String type, Long boardSeq, String eventId, Instant sentAt, Object payload) {

    public static BoardEvent taskCreated(TaskResponse task, long boardSeq) {
        return new BoardEvent("TASK_CREATED", boardSeq, UUID.randomUUID().toString(), Instant.now(),
                Map.of("task", task));
    }

    public static BoardEvent taskUpdated(TaskResponse task, long boardSeq) {
        return new BoardEvent("TASK_UPDATED", boardSeq, UUID.randomUUID().toString(), Instant.now(),
                Map.of("task", task));
    }

    public static BoardEvent taskDeleted(String taskId, long boardSeq) {
        return new BoardEvent("TASK_DELETED", boardSeq, UUID.randomUUID().toString(), Instant.now(),
                Map.of("taskId", taskId));
    }

    public static BoardEvent resyncRequired(long expectedBoardSeq) {
        return new BoardEvent("RESYNC_REQUIRED", null, UUID.randomUUID().toString(), Instant.now(),
                Map.of("expectedBoardSeq", expectedBoardSeq));
    }
}