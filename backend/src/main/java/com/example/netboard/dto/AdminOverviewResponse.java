package com.example.netboard.dto;

import java.util.List;
import java.util.Map;

public record AdminOverviewResponse(
        long usersTotal,
        long membersActive,
        long pendingUsers,
        long tasksTotal,
        Map<String, Long> tasksByStatus,
        long overdueTasks,
        long boardSeq,
        int onlineSessions,
        List<AuditItem> recentAudit
) {
}