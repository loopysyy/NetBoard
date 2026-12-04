package com.example.netboard.web;

import com.example.netboard.dto.CommentCreateRequest;
import com.example.netboard.dto.CommentItem;
import com.example.netboard.dto.CommentListResponse;
import com.example.netboard.security.AuthInterceptor;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.service.CommentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tasks/{taskId}/comments")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping
    public CommentListResponse list(@PathVariable String taskId,
                                    @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        return commentService.list(taskId, session);
    }

    @PostMapping
    public ResponseEntity<CommentItem> create(@PathVariable String taskId,
                                              @RequestBody CommentCreateRequest request,
                                              @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.create(taskId, request, session));
    }
}