package com.example.netboard.dto;

import java.time.Instant;

public record CommentItem(String id, String taskId, String userId, String author, String content,
                          Instant createdAt) {
}