package com.example.netboard.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class TaskUpdateRequest {

    @NotNull(message = "expectedVersion 不能为空")
    @Min(value = 1, message = "expectedVersion 必须大于 0")
    private Long expectedVersion;

    @NotNull(message = "changes 不能为空")
    @Valid
    private TaskChanges changes;

    public Long getExpectedVersion() {
        return expectedVersion;
    }

    public void setExpectedVersion(Long expectedVersion) {
        this.expectedVersion = expectedVersion;
    }

    public TaskChanges getChanges() {
        return changes;
    }

    public void setChanges(TaskChanges changes) {
        this.changes = changes;
    }
}