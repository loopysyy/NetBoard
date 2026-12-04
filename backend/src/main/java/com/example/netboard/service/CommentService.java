package com.example.netboard.service;

import com.example.netboard.domain.AuditLogEntity;
import com.example.netboard.domain.CommentEntity;
import com.example.netboard.domain.TaskEntity;
import com.example.netboard.domain.UserEntity;
import com.example.netboard.dto.CommentCreateRequest;
import com.example.netboard.dto.CommentItem;
import com.example.netboard.dto.CommentListResponse;
import com.example.netboard.exception.ApiErrors;
import com.example.netboard.repository.AuditLogRepository;
import com.example.netboard.repository.CommentRepository;
import com.example.netboard.repository.TaskRepository;
import com.example.netboard.repository.UserRepository;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.validation.TextRules;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Comments on tasks. Comments never advance a task version and never consume a board sequence
 * number, so they cannot disturb the optimistic-concurrency or WebSocket gap-detection protocols.
 */
@Service
public class CommentService {

    static final int MAX_CONTENT_LENGTH = 500;

    private final CommentRepository commentRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final BoardSeqService boardSeqService;

    public CommentService(CommentRepository commentRepository, TaskRepository taskRepository,
                          UserRepository userRepository, AuditLogRepository auditLogRepository,
                          BoardSeqService boardSeqService) {
        this.commentRepository = commentRepository;
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.boardSeqService = boardSeqService;
    }

    @Transactional(readOnly = true)
    public CommentListResponse list(String taskId, SessionInfo actor) {
        TaskEntity task = taskRepository.findById(taskId).orElseThrow(() -> ApiErrors.taskNotFound(taskId));
        requireCommentPermission(task, actor);
        List<CommentItem> items = commentRepository.findByTaskIdOrderByCreatedAtAscIdAsc(taskId).stream()
                .map(this::toItem)
                .toList();
        return new CommentListResponse(items);
    }

    @Transactional
    public CommentItem create(String taskId, CommentCreateRequest request, SessionInfo actor) {
        TaskEntity task = taskRepository.findById(taskId).orElseThrow(() -> ApiErrors.taskNotFound(taskId));
        requireCommentPermission(task, actor);

        String content = request == null ? null : TextRules.normalizeOptional(request.getContent());
        if (content == null) {
            throw ApiErrors.validation(Map.of("content", "评论内容不能为空"));
        }
        int length = content.codePointCount(0, content.length());
        if (length < 1 || length > MAX_CONTENT_LENGTH) {
            throw ApiErrors.validation(Map.of("content",
                    "评论长度必须为 1 到 " + MAX_CONTENT_LENGTH + " 个字符"));
        }

        String author = userRepository.findById(actor.userId())
                .map(UserEntity::getNickname)
                .orElse(actor.nickname());
        Instant now = Instant.now();
        CommentEntity entity = new CommentEntity(UUID.randomUUID().toString(), taskId, actor.userId(),
                author, content, now);
        commentRepository.save(entity);

        // Optional audit trail; records the *current* board sequence without advancing it.
        auditLogRepository.save(new AuditLogEntity("COMMENT_CREATED", taskId, task.getTitle(),
                author, actor.role(), boardSeqService.currentSequence(), now));
        return toItem(entity);
    }

    private void requireCommentPermission(TaskEntity task, SessionInfo actor) {
        if (!actor.isAdmin() && !actor.userId().equals(task.getAssigneeUserId())) {
            throw ApiErrors.forbidden("只能评论指派给自己的任务");
        }
    }

    private CommentItem toItem(CommentEntity entity) {
        return new CommentItem(entity.getId(), entity.getTaskId(), entity.getUserId(), entity.getAuthor(),
                entity.getContent(), entity.getCreatedAt());
    }
}