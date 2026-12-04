package com.example.netboard.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Task comment. Comments are deliberately outside the task version/boardSeq protocol: they never
 * change a task version and never consume a board sequence number.
 */
@Entity
@Table(name = "comments")
public class CommentEntity {

    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "task_id", nullable = false, length = 36)
    private String taskId;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "author", nullable = false, length = 48)
    private String author;

    @Column(name = "content", nullable = false, length = 1000)
    private String content;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CommentEntity() {
        // JPA
    }

    public CommentEntity(String id, String taskId, String userId, String author, String content,
                         Instant createdAt) {
        this.id = id;
        this.taskId = taskId;
        this.userId = userId;
        this.author = author;
        this.content = content;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getTaskId() {
        return taskId;
    }

    public String getUserId() {
        return userId;
    }

    public String getAuthor() {
        return author;
    }

    public String getContent() {
        return content;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}