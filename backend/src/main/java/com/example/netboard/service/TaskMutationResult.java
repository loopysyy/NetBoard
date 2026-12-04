package com.example.netboard.service;

import com.example.netboard.dto.TaskResponse;

/**
 * Outcome of a committed task mutation. The controller broadcasts the corresponding board
 * event only after the service transaction has returned (i.e. after commit).
 */
public record TaskMutationResult(String eventType, String taskId, TaskResponse task, long boardSeq) {

    public static TaskMutationResult created(TaskResponse task, long boardSeq) {
        return new TaskMutationResult("TASK_CREATED", task.id(), task, boardSeq);
    }

    public static TaskMutationResult updated(TaskResponse task, long boardSeq) {
        return new TaskMutationResult("TASK_UPDATED", task.id(), task, boardSeq);
    }

    public static TaskMutationResult deleted(String taskId, long boardSeq) {
        return new TaskMutationResult("TASK_DELETED", taskId, null, boardSeq);
    }
}