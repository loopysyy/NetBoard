package com.example.netboard.dto;

import java.util.List;

public record UserAdminListResponse(List<UserAdminResponse> items, long total) {
}