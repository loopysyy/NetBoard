package com.example.netboard.dto;

import java.util.List;

public record TaskListResponse(List<TaskResponse> tasks, long boardSeq) {
}