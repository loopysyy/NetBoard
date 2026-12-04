package com.example.netboard.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Admin review decision for a task waiting in REVIEW.
 * {@code approved} true moves the task to DONE, false sends it back to DOING with an optional reason.
 */
public class TaskReviewRequest {

    @NotNull(message = "expectedVersion 不能为空")
    @Min(value = 1, message = "expectedVersion 必须大于 0")
    private Long expectedVersion;

    @NotNull(message = "approved 不能为空")
    private Boolean approved;

    private String comment;

    public Long getExpectedVersion() {
        return expectedVersion;
    }

    public void setExpectedVersion(Long expectedVersion) {
        this.expectedVersion = expectedVersion;
    }

    public Boolean getApproved() {
        return approved;
    }

    public void setApproved(Boolean approved) {
        this.approved = approved;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }
}