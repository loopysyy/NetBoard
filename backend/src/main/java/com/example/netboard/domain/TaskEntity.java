package com.example.netboard.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Task aggregate. The version column is maintained by explicit version-conditioned UPDATE
 * statements ({@code WHERE version = :expectedVersion}) instead of a JPA @Version so that the
 * externally visible version starts at 1 and the conditional update is auditable in SQL.
 *
 * <p>The textual {@code assignee} is derived from {@code assigneeUserId}: the service layer looks
 * up the ACTIVE account and copies its nickname, so the board can render assignees without a join.</p>
 */
@Entity
@Table(name = "tasks")
public class TaskEntity {

    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "title", nullable = false, length = 240)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private TaskStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 12)
    private Priority priority;

    @Column(name = "assignee", length = 120)
    private String assignee;

    @Column(name = "assignee_user_id", length = 36)
    private String assigneeUserId;

    @Column(name = "due_date")
    private LocalDate dueDate;

    /** Percentage 0..100. Mapped to TINYINT so ddl-auto=validate accepts the migration's column. */
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "progress", nullable = false, columnDefinition = "TINYINT")
    private int progress;

    /** JSON array of tag strings, e.g. {@code ["后端","接口"]}; null when the task has no tags. */
    @Column(name = "tags", length = 255)
    private String tags;

    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false, length = 64)
    private String updatedBy;

    protected TaskEntity() {
        // JPA
    }

    public TaskEntity(String id, String title, String description, TaskStatus status, Priority priority,
                      String assignee, String assigneeUserId, LocalDate dueDate, int progress, String tags,
                      long version, Instant createdAt, Instant updatedAt, String updatedBy) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.status = status;
        this.priority = priority;
        this.assignee = assignee;
        this.assigneeUserId = assigneeUserId;
        this.dueDate = dueDate;
        this.progress = progress;
        this.tags = tags;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.updatedBy = updatedBy;
    }

    public String getId() {
        return id;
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

    public int getProgress() {
        return progress;
    }

    public String getTags() {
        return tags;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}