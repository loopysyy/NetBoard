package com.example.netboard.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Append-only operation audit used by the "recent activity" and admin audit panels (FR-15).
 * Deliberately does not contain tokens, join codes or other credentials.
 */
@Entity
@Table(name = "audit_log")
public class AuditLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_type", nullable = false, length = 24)
    private String eventType;

    @Column(name = "task_id", nullable = false, length = 36)
    private String taskId;

    @Column(name = "task_title", length = 240)
    private String taskTitle;

    @Column(name = "actor", nullable = false, length = 64)
    private String actor;

    @Column(name = "actor_role", length = 12)
    private String actorRole;

    @Column(name = "board_seq", nullable = false)
    private long boardSeq;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuditLogEntity() {
        // JPA
    }

    public AuditLogEntity(String eventType, String taskId, String taskTitle, String actor,
                          String actorRole, long boardSeq, Instant createdAt) {
        this.eventType = eventType;
        this.taskId = taskId;
        this.taskTitle = taskTitle;
        this.actor = actor;
        this.actorRole = actorRole;
        this.boardSeq = boardSeq;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getEventType() {
        return eventType;
    }

    public String getTaskId() {
        return taskId;
    }

    public String getTaskTitle() {
        return taskTitle;
    }

    public String getActor() {
        return actor;
    }

    public String getActorRole() {
        return actorRole;
    }

    public long getBoardSeq() {
        return boardSeq;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}