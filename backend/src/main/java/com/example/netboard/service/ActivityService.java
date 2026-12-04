package com.example.netboard.service;

import com.example.netboard.domain.AuditLogEntity;
import com.example.netboard.dto.ActivityResponse;
import com.example.netboard.repository.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ActivityService {

    private final AuditLogRepository auditLogRepository;

    public ActivityService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public ActivityResponse recent() {
        List<ActivityResponse.ActivityItem> items = auditLogRepository.findTop50ByOrderByIdDesc().stream()
                .map(this::toItem)
                .toList();
        return new ActivityResponse(items);
    }

    public ActivityResponse.ActivityItem toItem(AuditLogEntity entity) {
        return new ActivityResponse.ActivityItem(entity.getId(), entity.getEventType(),
                entity.getTaskId(), entity.getTaskTitle(), entity.getActor(), entity.getActorRole(),
                entity.getBoardSeq(), entity.getCreatedAt());
    }
}