package com.example.netboard.dto;

import com.example.netboard.domain.Priority;
import com.example.netboard.domain.TaskStatus;
import com.example.netboard.validation.UnicodeLength;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public class TaskCreateRequest {

    @NotNull(message = "标题不能为空")
    @UnicodeLength(min = 1, max = 60, trim = true, message = "标题长度必须为 1 到 60 个字符")
    private String title;

    @UnicodeLength(min = 0, max = 500, trim = true, message = "描述长度不能超过 500 个字符")
    private String description;

    @NotNull(message = "状态不能为空")
    private TaskStatus status = TaskStatus.TODO;

    @NotNull(message = "优先级不能为空")
    private Priority priority = Priority.MEDIUM;

    /** Legacy free-text assignee (ignored: the server derives it from {@link #assigneeUserId}). */
    @UnicodeLength(min = 0, max = 30, trim = true, message = "指派人长度不能超过 30 个字符")
    private String assignee;

    @UnicodeLength(min = 0, max = 36, trim = true, message = "指派人 ID 长度不能超过 36 个字符")
    private String assigneeUserId;

    private LocalDate dueDate;

    @Min(value = 0, message = "进度必须为 0 到 100")
    @Max(value = 100, message = "进度必须为 0 到 100")
    private Integer progress;

    private List<String> tags;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public String getAssignee() {
        return assignee;
    }

    public void setAssignee(String assignee) {
        this.assignee = assignee;
    }

    public String getAssigneeUserId() {
        return assigneeUserId;
    }

    public void setAssigneeUserId(String assigneeUserId) {
        this.assigneeUserId = assigneeUserId;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public Integer getProgress() {
        return progress;
    }

    public void setProgress(Integer progress) {
        this.progress = progress;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }
}