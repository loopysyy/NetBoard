package com.example.netboard.web;

import com.example.netboard.dto.AdminAuditResponse;
import com.example.netboard.dto.AdminOverviewResponse;
import com.example.netboard.dto.AdminSettingsResponse;
import com.example.netboard.dto.AdminUpdateUserRequest;
import com.example.netboard.dto.UserAdminListResponse;
import com.example.netboard.dto.UserAdminResponse;
import com.example.netboard.security.AuthInterceptor;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.service.AdminService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin-only endpoints. The role check is duplicated by {@code AdminInterceptor} so a future
 * mapping change cannot silently expose the back office.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/overview")
    public AdminOverviewResponse overview(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        requireAdmin(session);
        return adminService.overview();
    }

    @GetMapping("/users")
    public UserAdminListResponse users(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String role,
                                       @RequestParam(required = false) String q) {
        requireAdmin(session);
        return adminService.listUsers(status, role, q);
    }

    @PostMapping("/users/{id}/approve")
    public UserAdminResponse approve(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session,
                                     @PathVariable String id) {
        requireAdmin(session);
        return adminService.approve(id, session);
    }

    @PostMapping("/users/{id}/reject")
    public UserAdminResponse reject(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session,
                                    @PathVariable String id) {
        requireAdmin(session);
        return adminService.reject(id, session);
    }

    @PatchMapping("/users/{id}")
    public UserAdminResponse updateUser(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session,
                                        @PathVariable String id,
                                        @RequestBody AdminUpdateUserRequest request) {
        requireAdmin(session);
        return adminService.updateUser(id, request, session);
    }

    @GetMapping("/audit")
    public AdminAuditResponse audit(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session,
                                    @RequestParam(required = false) Integer limit) {
        requireAdmin(session);
        return adminService.audit(limit);
    }

    @GetMapping("/settings")
    public AdminSettingsResponse settings(@RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        requireAdmin(session);
        return adminService.settings();
    }

    private void requireAdmin(SessionInfo session) {
        if (!session.isAdmin()) {
            throw com.example.netboard.exception.ApiErrors.forbidden("需要管理员权限");
        }
    }
}