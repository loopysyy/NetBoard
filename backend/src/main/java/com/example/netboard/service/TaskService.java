package com.example.netboard.service;

import com.example.netboard.config.AppProperties;
import com.example.netboard.domain.AuditLogEntity;
import com.example.netboard.domain.CommentEntity;
import com.example.netboard.domain.Priority;
import com.example.netboard.domain.TaskEntity;
import com.example.netboard.domain.TaskStatus;
import com.example.netboard.domain.UserEntity;
import com.example.netboard.domain.UserStatus;
import com.example.netboard.dto.TaskChanges;
import com.example.netboard.dto.TaskCreateRequest;
import com.example.netboard.dto.TaskListResponse;
import com.example.netboard.dto.TaskResponse;
import com.example.netboard.dto.TaskUpdateRequest;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Task use cases. Every mutation (a) validates, (b) authorizes the actor, (c) takes the board
 * sequence lock, (d) performs a version-conditioned write, (e) appends an audit entry — all in one
 * transaction. Events are emitted by the web layer after commit.
 *
 * <p>Authorization lives here (not in the controller) so it cannot be bypassed by another caller.</p>
 */
@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final AuditLogRepository auditLogRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final BoardSeqService boardSeqService;
    private final AppProperties properties;

    public TaskService(TaskRepository taskRepository, AuditLogRepository auditLogRepository,
                       CommentRepository commentRepository, UserRepository userRepository,
                       BoardSeqService boardSeqService, AppProperties properties) {
        this.taskRepository = taskRepository;
        this.auditLogRepository = auditLogRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.boardSeqService = boardSeqService;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public List<TaskEntity> listEntities() {
        return taskRepository.findAllOrdered();
    }

    @Transactional(readOnly = true)
    public TaskEntity requireTask(String id) {
        return taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
    }

    @Transactional(readOnly = true)
    public long currentBoardSeq() {
        return boardSeqService.currentSequence();
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(String id) {
        TaskEntity task = requireTask(id);
        return TaskMapper.toResponse(task, commentRepository.countByTaskId(id));
    }

    @Transactional(readOnly = true)
    public TaskListResponse list() {
        List<TaskEntity> entities = taskRepository.findAllOrdered();
        Map<String, Long> commentCounts = commentCounts(entities);
        List<TaskResponse> tasks = entities.stream()
                .map(entity -> TaskMapper.toResponse(entity, commentCounts.getOrDefault(entity.getId(), 0L)))
                .toList();
        return new TaskListResponse(tasks, boardSeqService.currentSequence());
    }

    @Transactional
    public TaskMutationResult create(TaskCreateRequest request, SessionInfo actor) {
        requireAdmin(actor);

        Map<String, String> errors = TextRules.newErrors();
        String title = TextRules.requireText("title", request.getTitle(), 1, 60, errors);
        String description = normalizeOptionalText("description", request.getDescription(), 500, errors);
        TaskStatus status = request.getStatus() == null ? TaskStatus.TODO : request.getStatus();
        Priority priority = request.getPriority() == null ? Priority.MEDIUM : request.getPriority();
        LocalDate dueDate = request.getDueDate();
        TextRules.validateDueDate(dueDate, errors);

        int progress = normalizeProgress(request.getProgress(), 0, errors);
        List<String> tags = normalizeTags(request.getTags(), errors);
        UserEntity assignee = resolveAssignee(request.getAssigneeUserId(), errors);

        if (!errors.isEmpty()) {
            throw ApiErrors.validation(errors);
        }

        // Acquire the board lock before the limit check so two concurrent creates cannot both pass.
        long boardSeq = boardSeqService.nextSequence();
        long existing = taskRepository.count();
        if (existing >= properties.getMaxTasks()) {
            throw ApiErrors.taskLimitReached(properties.getMaxTasks());
        }

        Instant now = Instant.now();
        String id = UUID.randomUUID().toString();
        TaskEntity entity = new TaskEntity(id, title, description, status, priority,
                assignee == null ? null : assignee.getNickname(),
                assignee == null ? null : assignee.getId(),
                dueDate, progress, TagsCodec.format(tags), 1, now, now, actor.nickname());
        taskRepository.saveAndFlush(entity);
        auditLogRepository.save(new AuditLogEntity("TASK_CREATED", id, title, actor.nickname(),
                actor.role(), boardSeq, now));
        return TaskMutationResult.created(TaskMapper.toResponse(entity), boardSeq);
    }

    @Transactional
    public TaskMutationResult update(String id, TaskUpdateRequest request, SessionInfo actor) {
        TaskEntity current = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));

        TaskChanges changes = request.getChanges();
        if (changes == null || changes.isEmpty()) {
            throw ApiErrors.validation(Map.of("changes", "至少需要提交一个要修改的字段"));
        }

        if (!actor.isAdmin()) {
            requireOwnTask(current, actor);
            List<String> forbidden = changes.forbiddenFieldsForMember();
            if (!forbidden.isEmpty()) {
                throw ApiErrors.fieldForbidden(forbidden);
            }
        }

        long expectedVersion = request.getExpectedVersion();
        if (current.getVersion() != expectedVersion) {
            throw ApiErrors.versionConflict(TaskMapper.toResponse(current,
                    commentRepository.countByTaskId(id)));
        }

        String title = current.getTitle();
        String description = current.getDescription();
        TaskStatus status = current.getStatus();
        Priority priority = current.getPriority();
        String assignee = current.getAssignee();
        String assigneeUserId = current.getAssigneeUserId();
        LocalDate dueDate = current.getDueDate();
        int progress = current.getProgress();
        String tags = current.getTags();

        Map<String, String> errors = TextRules.newErrors();
        if (changes.isTitlePresent()) {
            title = TextRules.requireText("title", changes.getTitle(), 1, 60, errors);
        }
        if (changes.isDescriptionPresent()) {
            description = normalizeOptionalText("description", changes.getDescription(), 500, errors);
        }
        if (changes.isStatusPresent()) {
            if (changes.getStatus() == null) {
                errors.put("status", "状态不能为空");
            } else {
                status = changes.getStatus();
            }
        }
        if (changes.isPriorityPresent()) {
            if (changes.getPriority() == null) {
                errors.put("priority", "优先级不能为空");
            } else {
                priority = changes.getPriority();
            }
        }
        if (changes.isAssigneeUserIdPresent()) {
            UserEntity resolved = resolveAssignee(changes.getAssigneeUserId(), errors);
            assignee = resolved == null ? null : resolved.getNickname();
            assigneeUserId = resolved == null ? null : resolved.getId();
        }
        if (changes.isDueDatePresent()) {
            dueDate = changes.getDueDate();
            TextRules.validateDueDate(dueDate, errors);
        }
        if (changes.isProgressPresent()) {
            progress = normalizeProgress(changes.getProgress(), progress, errors);
        }
        if (changes.isTagsPresent()) {
            tags = TagsCodec.format(normalizeTags(changes.getTags(), errors));
        }
        if (!errors.isEmpty()) {
            throw ApiErrors.validation(errors);
        }

        // Lock the board only after the payload is known to be valid, so bad requests do not
        // serialize the whole board.
        long boardSeq = boardSeqService.nextSequence();
        Instant now = Instant.now();
        int updated = taskRepository.updateIfVersionMatches(id, expectedVersion, title, description,
                status, priority, assignee, assigneeUserId, dueDate, progress, tags, now, actor.nickname());
        if (updated == 0) {
            TaskEntity latest = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
            throw ApiErrors.versionConflict(TaskMapper.toResponse(latest,
                    commentRepository.countByTaskId(id)));
        }
        TaskEntity updatedEntity = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
        auditLogRepository.save(new AuditLogEntity("TASK_UPDATED", id, title, actor.nickname(),
                actor.role(), boardSeq, now));
        return TaskMutationResult.updated(TaskMapper.toResponse(updatedEntity,
                commentRepository.countByTaskId(id)), boardSeq);
    }

    @Transactional
    public TaskMutationResult delete(String id, long expectedVersion, SessionInfo actor) {
        requireAdmin(actor);
        TaskEntity current = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
        if (current.getVersion() != expectedVersion) {
            throw ApiErrors.versionConflict(TaskMapper.toResponse(current,
                    commentRepository.countByTaskId(id)));
        }
        long boardSeq = boardSeqService.nextSequence();
        int deleted = taskRepository.deleteIfVersionMatches(id, expectedVersion);
        if (deleted == 0) {
            TaskEntity latest = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
            throw ApiErrors.versionConflict(TaskMapper.toResponse(latest,
                    commentRepository.countByTaskId(id)));
        }
        auditLogRepository.save(new AuditLogEntity("TASK_DELETED", id, current.getTitle(),
                actor.nickname(), actor.role(), boardSeq, Instant.now()));
        return TaskMutationResult.deleted(id, boardSeq);
    }

    /**
     * MEMBER claims an unassigned TODO task. The write is conditioned on id + version + state, so a
     * second member (or a stale client) can never steal the task.
     */
    @Transactional
    public TaskMutationResult claim(String id, long expectedVersion, SessionInfo actor) {
        if (actor.isAdmin()) {
            throw ApiErrors.forbidden("仅成员可以认领任务");
        }
        TaskEntity current = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
        if (current.getVersion() != expectedVersion) {
            throw ApiErrors.versionConflict(responseOf(current));
        }
        if (current.getStatus() != TaskStatus.TODO || current.getAssigneeUserId() != null) {
            throw ApiErrors.taskStateInvalid("任务已被认领或当前状态不可认领", responseOf(current));
        }

        long boardSeq = boardSeqService.nextSequence();
        Instant now = Instant.now();
        int updated = taskRepository.claimIfAvailable(id, expectedVersion, actor.nickname(),
                actor.userId(), actor.nickname(), now);
        if (updated == 0) {
            TaskEntity latest = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
            if (latest.getVersion() != expectedVersion) {
                throw ApiErrors.versionConflict(responseOf(latest));
            }
            throw ApiErrors.taskStateInvalid("任务已被认领或当前状态不可认领", responseOf(latest));
        }
        TaskEntity updatedEntity = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
        auditLogRepository.save(new AuditLogEntity("TASK_CLAIMED", id, updatedEntity.getTitle(),
                actor.nickname(), actor.role(), boardSeq, now));
        return TaskMutationResult.updated(responseOf(updatedEntity), boardSeq);
    }

    /**
     * The assignee submits a DOING task whose progress reached 100%. The task becomes REVIEW and
     * waits for an administrator decision.
     */
    @Transactional
    public TaskMutationResult submit(String id, long expectedVersion, SessionInfo actor) {
        TaskEntity current = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
        if (!actor.userId().equals(current.getAssigneeUserId())) {
            throw ApiErrors.forbidden("只能提交指派给自己的任务");
        }
        if (current.getStatus() != TaskStatus.DOING) {
            throw ApiErrors.taskStateInvalid("只有进行中的任务可以提交审核", responseOf(current));
        }
        if (current.getProgress() != 100) {
            throw ApiErrors.validation(Map.of("progress", "进度达到 100% 后才能提交审核"));
        }
        if (current.getVersion() != expectedVersion) {
            throw ApiErrors.versionConflict(responseOf(current));
        }

        long boardSeq = boardSeqService.nextSequence();
        Instant now = Instant.now();
        int updated = taskRepository.submitForReviewIfInProgress(id, expectedVersion,
                actor.nickname(), now);
        if (updated == 0) {
            TaskEntity latest = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
            if (latest.getVersion() != expectedVersion) {
                throw ApiErrors.versionConflict(responseOf(latest));
            }
            throw ApiErrors.taskStateInvalid("只有进行中的任务可以提交审核", responseOf(latest));
        }
        TaskEntity updatedEntity = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
        auditLogRepository.save(new AuditLogEntity("TASK_SUBMITTED", id, updatedEntity.getTitle(),
                actor.nickname(), actor.role(), boardSeq, now));
        return TaskMutationResult.updated(responseOf(updatedEntity), boardSeq);
    }

    /**
     * ADMIN reviews a REVIEW task: approve -> DONE, reject -> back to DOING. A non-empty comment is
     * stored as a normal task comment (admin identity) so the assignee can see why it was rejected.
     */
    @Transactional
    public TaskMutationResult review(String id, long expectedVersion, boolean approved, String comment,
                                     SessionInfo actor) {
        requireAdmin(actor);
        TaskEntity current = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
        if (current.getStatus() != TaskStatus.REVIEW) {
            throw ApiErrors.taskStateInvalid("只有待审核的任务可以审核", responseOf(current));
        }
        if (current.getVersion() != expectedVersion) {
            throw ApiErrors.versionConflict(responseOf(current));
        }

        String normalizedComment = TextRules.normalizeOptional(comment);
        if (normalizedComment != null) {
            int length = normalizedComment.codePointCount(0, normalizedComment.length());
            if (length > 500) {
                throw ApiErrors.validation(Map.of("comment", "审核意见长度不能超过 500 个字符"));
            }
        }

        long boardSeq = boardSeqService.nextSequence();
        Instant now = Instant.now();
        TaskStatus target = approved ? TaskStatus.DONE : TaskStatus.DOING;
        int updated = taskRepository.reviewIfInReview(id, expectedVersion, target, actor.nickname(), now);
        if (updated == 0) {
            TaskEntity latest = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
            if (latest.getVersion() != expectedVersion) {
                throw ApiErrors.versionConflict(responseOf(latest));
            }
            throw ApiErrors.taskStateInvalid("只有待审核的任务可以审核", responseOf(latest));
        }
        TaskEntity updatedEntity = taskRepository.findById(id).orElseThrow(() -> ApiErrors.taskNotFound(id));
        if (normalizedComment != null) {
            String author = userRepository.findById(actor.userId())
                    .map(UserEntity::getNickname)
                    .orElse(actor.nickname());
            commentRepository.save(new CommentEntity(UUID.randomUUID().toString(), id, actor.userId(),
                    author, normalizedComment, now));
        }
        String eventType = approved ? "TASK_APPROVED" : "TASK_REJECTED";
        auditLogRepository.save(new AuditLogEntity(eventType, id, updatedEntity.getTitle(),
                actor.nickname(), actor.role(), boardSeq, now));
        return TaskMutationResult.updated(TaskMapper.toResponse(updatedEntity,
                commentRepository.countByTaskId(id)), boardSeq);
    }

    /** Reloads the full task response (including comment count) for the given entity. */
    private TaskResponse responseOf(TaskEntity task) {
        return TaskMapper.toResponse(task, commentRepository.countByTaskId(task.getId()));
    }

    /** MEMBERs may only touch tasks assigned to themselves. */
    public void requireOwnTask(TaskEntity task, SessionInfo actor) {
        if (!actor.isAdmin() && !actor.userId().equals(task.getAssigneeUserId())) {
            throw ApiErrors.forbidden("只能修改指派给自己的任务");
        }
    }

    private void requireAdmin(SessionInfo actor) {
        if (!actor.isAdmin()) {
            throw ApiErrors.forbidden("仅管理员可以执行该操作");
        }
    }

    private UserEntity resolveAssignee(String assigneeUserId, Map<String, String> errors) {
        String normalized = TextRules.normalizeOptional(assigneeUserId);
        if (normalized == null) {
            return null;
        }
        Optional<UserEntity> user = userRepository.findById(normalized);
        if (user.isEmpty()) {
            errors.put("assigneeUserId", "指派人不存在");
            return null;
        }
        if (user.get().getStatus() != UserStatus.ACTIVE) {
            errors.put("assigneeUserId", "只能指派给已启用的账号");
            return null;
        }
        return user.get();
    }

    private int normalizeProgress(Integer progress, int fallback, Map<String, String> errors) {
        if (progress == null) {
            return fallback;
        }
        if (progress < 0 || progress > 100) {
            errors.put("progress", "进度必须为 0 到 100");
        }
        return progress;
    }

    private List<String> normalizeTags(List<String> raw, Map<String, String> errors) {
        if (raw == null) {
            return List.of();
        }
        if (raw.size() > 5) {
            errors.put("tags", "标签最多 5 个");
        }
        List<String> result = new ArrayList<>();
        for (String tag : raw) {
            String normalized = tag == null ? "" : tag.strip();
            int length = normalized.codePointCount(0, normalized.length());
            if (length < 1 || length > 16) {
                errors.put("tags", "每个标签长度必须为 1 到 16 个字符");
            }
            if (normalized.indexOf(',') >= 0) {
                errors.put("tags", "标签不能包含逗号");
            }
            result.add(normalized);
        }
        return List.copyOf(result);
    }

    private Map<String, Long> commentCounts(List<TaskEntity> entities) {
        if (entities.isEmpty()) {
            return Map.of();
        }
        List<String> ids = entities.stream().map(TaskEntity::getId).toList();
        Map<String, Long> counts = new HashMap<>();
        for (Object[] row : commentRepository.countByTaskIds(ids)) {
            counts.put((String) row[0], (Long) row[1]);
        }
        return counts;
    }

    private String normalizeOptionalText(String field, String value, int max, Map<String, String> errors) {
        String normalized = TextRules.normalizeOptional(value);
        if (normalized != null) {
            int length = normalized.codePointCount(0, normalized.length());
            if (length > max) {
                errors.put(field, field + " 长度不能超过 " + max + " 个字符");
            }
        }
        return normalized;
    }
}