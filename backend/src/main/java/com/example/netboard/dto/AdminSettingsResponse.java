package com.example.netboard.dto;

import java.util.List;

/**
 * Read-only server configuration for the admin settings page. The join code is masked and the
 * database password is never included.
 */
public record AdminSettingsResponse(
        String boardName,
        String joinCodeMasked,
        int maxTasks,
        int maxSessions,
        int maxWs,
        int maxComments,
        List<String> allowedOrigins,
        int serverPort,
        String database,
        String version
) {
}