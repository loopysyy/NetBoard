package com.example.netboard.repository;

import com.example.netboard.domain.CommentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface CommentRepository extends JpaRepository<CommentEntity, String> {

    List<CommentEntity> findByTaskIdOrderByCreatedAtAscIdAsc(String taskId);

    long countByTaskId(String taskId);

    @Query("select c.taskId, count(c) from CommentEntity c where c.taskId in :taskIds group by c.taskId")
    List<Object[]> countByTaskIds(@Param("taskIds") Collection<String> taskIds);
}