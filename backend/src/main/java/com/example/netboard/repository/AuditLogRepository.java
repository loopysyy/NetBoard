package com.example.netboard.repository;

import com.example.netboard.domain.AuditLogEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {

    List<AuditLogEntity> findTop50ByOrderByIdDesc();

    List<AuditLogEntity> findTop50ByTaskIdOrderByIdDesc(String taskId);

    List<AuditLogEntity> findAllByOrderByIdDesc(Pageable pageable);
}