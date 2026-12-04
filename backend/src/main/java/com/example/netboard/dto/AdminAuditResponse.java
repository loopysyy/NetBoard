package com.example.netboard.dto;

import java.util.List;

public record AdminAuditResponse(List<AuditItem> items) {
}