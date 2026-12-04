package com.example.netboard.security;

import com.example.netboard.dto.ErrorResponse;
import com.example.netboard.exception.ApiErrors;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * Second line of defence for /api/admin/**: the controller/service layer still checks the role, but
 * this interceptor rejects non-admin callers before the request reaches any handler.
 */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    private final ObjectMapper objectMapper;

    public AdminInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        Object attribute = request.getAttribute(AuthInterceptor.SESSION_ATTRIBUTE);
        if (attribute instanceof SessionInfo session && session.isAdmin()) {
            return true;
        }
        writeForbidden(response);
        return false;
    }

    private void writeForbidden(HttpServletResponse response) {
        try {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(),
                    ErrorResponse.of("FORBIDDEN", ApiErrors.forbidden("需要管理员权限").getMessage()));
        } catch (Exception ignored) {
            // Response is already committed; nothing else to do.
        }
    }
}