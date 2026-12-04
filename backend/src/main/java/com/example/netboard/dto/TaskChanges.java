package com.example.netboard.dto;

import com.example.netboard.domain.Priority;
import com.example.netboard.domain.TaskStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Partial task changes. Presence flags distinguish "field omitted" from "field explicitly
 * set to null" (needed to clear description/assignee/dueDate/tags).
 */
public class TaskChanges {

    /**
     * Fields a MEMBER may send when the task is assigned to them. Status changes go through the
     * dedicated claim/submit/review endpoints, never through PATCH.
     */
    public static final Set<String> MEMBER_FIELDS = Set.of("progress");

    private String title;
    private String description;
    private TaskStatus status;
    private Priority priority;
    private String assignee;
    private String assigneeUserId;
    private LocalDate dueDate;
    private Integer progress;
    private List<String> tags;

    private boolean titlePresent;
    private boolean descriptionPresent;
    private boolean statusPresent;
    private boolean priorityPresent;
    private boolean assigneePresent;
    private boolean assigneeUserIdPresent;
    private boolean dueDatePresent;
    private boolean progressPresent;
    private boolean tagsPresent;

    @JsonSetter("title")
    public void setTitle(String title) {
        this.title = title;
        this.titlePresent = true;
    }

    @JsonSetter("description")
    public void setDescription(String description) {
        this.description = description;
        this.descriptionPresent = true;
    }

    @JsonSetter("status")
    public void setStatus(TaskStatus status) {
        this.status = status;
        this.statusPresent = true;
    }

    @JsonSetter("priority")
    public void setPriority(Priority priority) {
        this.priority = priority;
        this.priorityPresent = true;
    }

    @JsonSetter("assignee")
    public void setAssignee(String assignee) {
        this.assignee = assignee;
        this.assigneePresent = true;
    }

    @JsonSetter("assigneeUserId")
    public void setAssigneeUserId(String assigneeUserId) {
        this.assigneeUserId = assigneeUserId;
        this.assigneeUserIdPresent = true;
    }

    @JsonSetter("dueDate")
    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
        this.dueDatePresent = true;
    }

    @JsonSetter("progress")
    public void setProgress(Integer progress) {
        this.progress = progress;
        this.progressPresent = true;
    }

    @JsonSetter("tags")
    public void setTags(List<String> tags) {
        this.tags = tags;
        this.tagsPresent = true;
    }

    @JsonIgnore
    public boolean isEmpty() {
        return !(titlePresent || descriptionPresent || statusPresent || priorityPresent
                || assigneePresent || assigneeUserIdPresent || dueDatePresent || progressPresent
                || tagsPresent);
    }

    /** Fields present in the request that the current role may not modify (MEMBER only). */
    @JsonIgnore
    public List<String> forbiddenFieldsForMember() {
        List<String> forbidden = new java.util.ArrayList<>();
        if (titlePresent) {
            forbidden.add("title");
        }
        if (statusPresent) {
            // Transitions are workflow endpoints (claim/submit/review); PATCH must not bypass them.
            forbidden.add("status");
        }
        if (descriptionPresent) {
            forbidden.add("description");
        }
        if (priorityPresent) {
            forbidden.add("priority");
        }
        if (assigneePresent) {
            forbidden.add("assignee");
        }
        if (assigneeUserIdPresent) {
            forbidden.add("assigneeUserId");
        }
        if (dueDatePresent) {
            forbidden.add("dueDate");
        }
        if (tagsPresent) {
            forbidden.add("tags");
        }
        return forbidden;
    }

    @JsonIgnore
    public boolean isTitlePresent() {
        return titlePresent;
    }

    @JsonIgnore
    public boolean isDescriptionPresent() {
        return descriptionPresent;
    }

    @JsonIgnore
    public boolean isStatusPresent() {
        return statusPresent;
    }

    @JsonIgnore
    public boolean isPriorityPresent() {
        return priorityPresent;
    }

    @JsonIgnore
    public boolean isAssigneePresent() {
        return assigneePresent;
    }

    @JsonIgnore
    public boolean isAssigneeUserIdPresent() {
        return assigneeUserIdPresent;
    }

    @JsonIgnore
    public boolean isDueDatePresent() {
        return dueDatePresent;
    }

    @JsonIgnore
    public boolean isProgressPresent() {
        return progressPresent;
    }

    @JsonIgnore
    public boolean isTagsPresent() {
        return tagsPresent;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getAssignee() {
        return assignee;
    }

    public String getAssigneeUserId() {
        return assigneeUserId;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public Integer getProgress() {
        return progress;
    }

    public List<String> getTags() {
        return tags;
    }
}