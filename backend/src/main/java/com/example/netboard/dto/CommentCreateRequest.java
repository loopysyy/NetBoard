package com.example.netboard.dto;

/**
 * Comment payload. Length is validated in code points by the service (1–500).
 */
public class CommentCreateRequest {

    private String content;

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}