package com.example.netboard.exception;

import com.example.netboard.dto.TaskResponse;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

public final class ApiErrors {

    private ApiErrors() {
    }

    public static ApiException unauthorized(String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static ApiException fieldForbidden(List<String> fields) {
        return new ApiException(HttpStatus.FORBIDDEN, "FIELD_FORBIDDEN",
                "当前角色不允许修改这些字段", Map.of("fields", fields));
    }

    public static ApiException validation(Map<String, String> fields) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "请求参数不合法",
                Map.of("fields", fields));
    }

    public static ApiException taskNotFound(String id) {
        return new ApiException(HttpStatus.NOT_FOUND, "TASK_NOT_FOUND", "任务不存在或已被删除",
                Map.of("taskId", id));
    }

    public static ApiException versionConflict(TaskResponse currentTask) {
        return new ApiException(HttpStatus.CONFLICT, "VERSION_CONFLICT",
                "该任务已被其他用户修改，请先查看最新版本",
                Map.of("currentTask", currentTask));
    }

    /** The task exists and is readable, but its current state does not allow the requested action. */
    public static ApiException taskStateInvalid(String message, TaskResponse currentTask) {
        return new ApiException(HttpStatus.CONFLICT, "TASK_STATE_INVALID", message,
                Map.of("currentTask", currentTask));
    }

    public static ApiException taskLimitReached(int limit) {
        return new ApiException(HttpStatus.CONFLICT, "TASK_LIMIT_REACHED",
                "看板任务数量已达上限 " + limit, Map.of("limit", limit));
    }

    public static ApiException rateLimited(String message, long retryAfterSeconds) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", message,
                Map.of("retryAfterSeconds", retryAfterSeconds));
    }

    public static ApiException sessionLimitReached(int limit) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "SESSION_LIMIT_REACHED",
                "在线会话数量已达上限 " + limit, Map.of("limit", limit));
    }

    public static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "用户名或密码不正确");
    }

    public static ApiException invalidJoinCode() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_JOIN_CODE", "加入码不正确");
    }

    public static ApiException accountPending() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_PENDING",
                "账号正在等待管理员审核", Map.of("status", "PENDING"));
    }

    public static ApiException accountDisabled(String status) {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                "账号已被禁用或拒绝，请联系管理员", Map.of("status", status));
    }

    public static ApiException usernameTaken(String username) {
        return new ApiException(HttpStatus.CONFLICT, "USERNAME_TAKEN",
                "用户名已被占用", Map.of("username", username));
    }

    public static ApiException userNotFound(String id) {
        return new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "用户不存在",
                Map.of("userId", id));
    }

    public static ApiException selfActionForbidden() {
        return new ApiException(HttpStatus.CONFLICT, "SELF_ACTION_FORBIDDEN",
                "不能禁用或降级自己的管理员账号");
    }

    public static ApiException lastAdmin() {
        return new ApiException(HttpStatus.CONFLICT, "LAST_ADMIN",
                "系统至少需要保留一个处于启用状态的管理员");
    }
}