package com.example.netboard.service;

import com.example.netboard.config.AppProperties;
import com.example.netboard.domain.TaskStatus;
import com.example.netboard.domain.UserEntity;
import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;
import com.example.netboard.dto.AdminAuditResponse;
import com.example.netboard.dto.AdminOverviewResponse;
import com.example.netboard.dto.AdminSettingsResponse;
import com.example.netboard.dto.AdminUpdateUserRequest;
import com.example.netboard.dto.AuditItem;
import com.example.netboard.dto.UserAdminListResponse;
import com.example.netboard.dto.UserAdminResponse;
import com.example.netboard.exception.ApiErrors;
import com.example.netboard.repository.AuditLogRepository;
import com.example.netboard.repository.TaskRepository;
import com.example.netboard.repository.UserRepository;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.security.SessionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Admin back office: board overview, account review/lifecycle, audit trail and read-only settings.
 * Every guard that protects the board from locking itself out lives here (not in the controller).
 */
@Service
public class AdminService {

    private static final String BOARD_NAME = "NetBoard 局域网协作任务看板";
    private static final String DATABASE_LABEL = "MySQL 8.4";
    private static final String VERSION = "1.0.0";
    private static final int MAX_COMMENTS = 500;
    private static final int DEFAULT_AUDIT_LIMIT = 50;
    private static final int MAX_AUDIT_LIMIT = 200;
    private static final int RECENT_AUDIT_SIZE = 10;

    private final UserRepository userRepository;
    private final TaskRepository taskRepository;
    private final AuditLogRepository auditLogRepository;
    private final SessionService sessionService;
    private final BoardSeqService boardSeqService;
    private final AppProperties properties;
    private final int serverPort;

    public AdminService(UserRepository userRepository, TaskRepository taskRepository,
                        AuditLogRepository auditLogRepository, SessionService sessionService,
                        BoardSeqService boardSeqService, AppProperties properties,
                        @Value("${server.port:8081}") int serverPort) {
        this.userRepository = userRepository;
        this.taskRepository = taskRepository;
        this.auditLogRepository = auditLogRepository;
        this.sessionService = sessionService;
        this.boardSeqService = boardSeqService;
        this.properties = properties;
        this.serverPort = serverPort;
    }

    @Transactional(readOnly = true)
    public AdminOverviewResponse overview() {
        Map<String, Long> tasksByStatus = new LinkedHashMap<>();
        for (TaskStatus status : TaskStatus.values()) {
            tasksByStatus.put(status.name(), 0L);
        }
        for (Object[] row : taskRepository.countGroupedByStatus()) {
            tasksByStatus.put(((TaskStatus) row[0]).name(), (Long) row[1]);
        }
        long overdue = taskRepository.countByDueDateBeforeAndStatusNot(LocalDate.now(), TaskStatus.DONE);

        return new AdminOverviewResponse(
                userRepository.count(),
                userRepository.countByRoleAndStatus(UserRole.MEMBER, UserStatus.ACTIVE),
                userRepository.countByStatus(UserStatus.PENDING),
                taskRepository.count(),
                tasksByStatus,
                overdue,
                boardSeqService.currentSequence(),
                sessionService.activeSessionCount(),
                recentAudit(RECENT_AUDIT_SIZE)
        );
    }

    @Transactional(readOnly = true)
    public UserAdminListResponse listUsers(String statusFilter, String roleFilter, String query) {
        UserStatus status = parseStatusFilter(statusFilter);
        UserRole role = parseRoleFilter(roleFilter);
        String needle = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);

        Set<String> onlineUserIds = sessionService.activeSessions().stream()
                .map(SessionInfo::userId)
                .collect(Collectors.toSet());

        List<UserAdminResponse> items = new ArrayList<>();
        for (UserEntity user : userRepository.findAllByOrderByCreatedAtAsc()) {
            if (status != null && user.getStatus() != status) {
                continue;
            }
            if (role != null && user.getRole() != role) {
                continue;
            }
            if (!needle.isEmpty() && !matches(user, needle)) {
                continue;
            }
            items.add(toAdmin(user, onlineUserIds.contains(user.getId())));
        }
        return new UserAdminListResponse(items, items.size());
    }

    @Transactional
    public UserAdminResponse approve(String userId, SessionInfo actor) {
        UserEntity user = requireUser(userId);
        Instant now = Instant.now();
        user.setStatus(UserStatus.ACTIVE);
        user.setApprovedAt(now);
        user.setApprovedBy(actor.username());
        user.setUpdatedAt(now);
        userRepository.save(user);
        return toAdmin(user);
    }

    @Transactional
    public UserAdminResponse reject(String userId, SessionInfo actor) {
        UserEntity user = requireUser(userId);
        Instant now = Instant.now();
        user.setStatus(UserStatus.REJECTED);
        user.setApprovedBy(actor.username());
        user.setUpdatedAt(now);
        userRepository.save(user);
        sessionService.revokeAllForUser(user.getId());
        return toAdmin(user);
    }

    @Transactional
    public UserAdminResponse updateUser(String userId, AdminUpdateUserRequest request, SessionInfo actor) {
        if (request == null || request.isEmpty()) {
            throw ApiErrors.validation(Map.of("changes", "至少需要提交一个要修改的字段"));
        }
        UserEntity user = requireUser(userId);
        Map<String, String> errors = new LinkedHashMap<>();

        UserStatus nextStatus = user.getStatus();
        UserRole nextRole = user.getRole();
        if (request.isStatusPresent()) {
            UserStatus requested = request.getStatus();
            if (requested != UserStatus.ACTIVE && requested != UserStatus.DISABLED) {
                errors.put("status", "状态只能设为 ACTIVE 或 DISABLED");
            } else {
                nextStatus = requested;
            }
        }
        if (request.isRolePresent()) {
            if (request.getRole() == null) {
                errors.put("role", "角色不能为空");
            } else {
                nextRole = request.getRole();
            }
        }
        if (!errors.isEmpty()) {
            throw ApiErrors.validation(errors);
        }

        boolean self = user.getId().equals(actor.userId());
        boolean downgrading = nextRole != UserRole.ADMIN;
        boolean disabling = nextStatus != UserStatus.ACTIVE;

        // The board-wide invariant wins over the self-action guard: a sole admin always gets
        // LAST_ADMIN, even when trying to disable or demote itself.
        boolean wasActiveAdmin = user.getRole() == UserRole.ADMIN && user.getStatus() == UserStatus.ACTIVE;
        boolean staysActiveAdmin = nextRole == UserRole.ADMIN && nextStatus == UserStatus.ACTIVE;
        if (wasActiveAdmin && !staysActiveAdmin
                && userRepository.countByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE) <= 1) {
            throw ApiErrors.lastAdmin();
        }
        if (self && (downgrading || disabling)) {
            throw ApiErrors.selfActionForbidden();
        }

        user.setRole(nextRole);
        user.setStatus(nextStatus);
        if (nextStatus == UserStatus.ACTIVE && user.getApprovedAt() == null) {
            user.setApprovedAt(Instant.now());
            user.setApprovedBy(actor.username());
        }
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);

        if (nextStatus != UserStatus.ACTIVE || nextRole != UserRole.ADMIN) {
            sessionService.revokeAllForUser(user.getId());
        }
        return toAdmin(user);
    }

    @Transactional(readOnly = true)
    public AdminAuditResponse audit(Integer limit) {
        int size = limit == null ? DEFAULT_AUDIT_LIMIT : Math.max(1, Math.min(limit, MAX_AUDIT_LIMIT));
        return new AdminAuditResponse(recentAudit(size));
    }

    @Transactional(readOnly = true)
    public AdminSettingsResponse settings() {
        return new AdminSettingsResponse(
                BOARD_NAME,
                maskJoinCode(properties.getJoinCode()),
                properties.getMaxTasks(),
                properties.getMaxSessions(),
                properties.getMaxWsConnections(),
                MAX_COMMENTS,
                properties.getAllowedOrigins(),
                serverPort,
                DATABASE_LABEL,
                VERSION
        );
    }

    private List<AuditItem> recentAudit(int size) {
        return auditLogRepository.findAllByOrderByIdDesc(PageRequest.of(0, size)).stream()
                .map(entry -> new AuditItem(entry.getId(), entry.getEventType(), entry.getTaskId(),
                        entry.getTaskTitle(), entry.getActor(), entry.getActorRole(),
                        entry.getBoardSeq(), entry.getCreatedAt()))
                .toList();
    }

    private UserAdminResponse toAdmin(UserEntity user) {
        return toAdmin(user, sessionService.isOnline(user.getId()));
    }

    private UserAdminResponse toAdmin(UserEntity user, boolean online) {
        long taskCount = taskRepository.countByAssigneeUserId(user.getId());
        return UserAdminResponse.of(UserMapper.toPublic(user), taskCount, online);
    }

    private UserEntity requireUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> ApiErrors.userNotFound(userId));
    }

    private boolean matches(UserEntity user, String needle) {
        return contains(user.getUsername(), needle)
                || contains(user.getNickname(), needle)
                || contains(user.getEmail(), needle);
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private UserStatus parseStatusFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UserStatus.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiErrors.validation(Map.of("status", "未知的账号状态"));
        }
    }

    private UserRole parseRoleFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UserRole.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiErrors.validation(Map.of("role", "未知的角色"));
        }
    }

    private String maskJoinCode(String value) {
        String code = value == null ? "" : value;
        if (code.length() <= 8) {
            return "****";
        }
        return code.substring(0, 4) + "****" + code.substring(code.length() - 4);
    }
}