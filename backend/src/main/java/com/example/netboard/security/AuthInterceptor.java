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
 * Requires a valid bearer token for every mutating/read board endpoint. Health and join stay
 * public. Missing/expired tokens produce the SPEC UNAUTHORIZED envelope.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String SESSION_ATTRIBUTE = "netboard.session";
    public static final String TOKEN_ATTRIBUTE = "netboard.token";

    private final SessionService sessionService;
    private final ObjectMapper objectMapper;

    public AuthInterceptor(SessionService sessionService, ObjectMapper objectMapper) {
        this.sessionService = sessionService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String authorization = request.getHeader("Authorization");
        String extracted = null;
        if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            extracted = authorization.substring(7).trim();
        }
        final String token = extracted;
        return sessionService.authenticate(token)
                .map(session -> {
                    request.setAttribute(SESSION_ATTRIBUTE, session);
                    request.setAttribute(TOKEN_ATTRIBUTE, token);
                    return true;
                })
                .orElseGet(() -> {
                    writeUnauthorized(response);
                    return false;
                });
    }

    private void writeUnauthorized(HttpServletResponse response) {
        try {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(),
                    ErrorResponse.of("UNAUTHORIZED", ApiErrors.unauthorized("").getMessage()));
        } catch (Exception ignored) {
            // Response is already committed; nothing else to do.
        }
    }
}