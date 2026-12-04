package com.example.netboard.repository;

import com.example.netboard.domain.Priority;
import com.example.netboard.domain.TaskEntity;
import com.example.netboard.domain.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface TaskRepository extends JpaRepository<TaskEntity, String> {

    @Query("select t from TaskEntity t order by t.createdAt asc, t.id asc")
    List<TaskEntity> findAllOrdered();

    long countByStatus(TaskStatus status);

    long countByAssignee(String assignee);

    long countByAssigneeUserId(String assigneeUserId);

    long countByDueDate(LocalDate dueDate);

    long countByDueDateBeforeAndStatusNot(LocalDate date, TaskStatus status);

    @Query("select t.status, count(t) from TaskEntity t group by t.status")
    List<Object[]> countGroupedByStatus();

    /**
     * Optimistic, version-conditioned update. Returns 1 only if the row still has the
     * expected version; 0 means "conflict or already deleted".
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update TaskEntity t
               set t.title = :title,
                   t.description = :description,
                   t.status = :status,
                   t.priority = :priority,
                   t.assignee = :assignee,
                   t.assigneeUserId = :assigneeUserId,
                   t.dueDate = :dueDate,
                   t.progress = :progress,
                   t.tags = :tags,
                   t.version = t.version + 1,
                   t.updatedAt = :updatedAt,
                   t.updatedBy = :updatedBy
             where t.id = :id
               and t.version = :expectedVersion
            """)
    int updateIfVersionMatches(@Param("id") String id,
                               @Param("expectedVersion") long expectedVersion,
                               @Param("title") String title,
                               @Param("description") String description,
                               @Param("status") TaskStatus status,
                               @Param("priority") Priority priority,
                               @Param("assignee") String assignee,
                               @Param("assigneeUserId") String assigneeUserId,
                               @Param("dueDate") LocalDate dueDate,
                               @Param("progress") int progress,
                               @Param("tags") String tags,
                               @Param("updatedAt") Instant updatedAt,
                               @Param("updatedBy") String updatedBy);

    /**
     * Conditional claim: only an unassigned TODO row at the expected version can be taken.
     * Returns 0 when another member won the race or the task is no longer claimable.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update TaskEntity t
               set t.assignee = :assignee,
                   t.assigneeUserId = :assigneeUserId,
                   t.status = com.example.netboard.domain.TaskStatus.DOING,
                   t.version = t.version + 1,
                   t.updatedBy = :actor,
                   t.updatedAt = :now
             where t.id = :id
               and t.version = :expectedVersion
               and t.status = com.example.netboard.domain.TaskStatus.TODO
               and t.assigneeUserId is null
            """)
    int claimIfAvailable(@Param("id") String id,
                         @Param("expectedVersion") long expectedVersion,
                         @Param("assignee") String assignee,
                         @Param("assigneeUserId") String assigneeUserId,
                         @Param("actor") String actor,
                         @Param("now") Instant now);

    /** DOING -> REVIEW, keeping every other field untouched. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update TaskEntity t
               set t.status = com.example.netboard.domain.TaskStatus.REVIEW,
                   t.version = t.version + 1,
                   t.updatedBy = :actor,
                   t.updatedAt = :now
             where t.id = :id
               and t.version = :expectedVersion
               and t.status = com.example.netboard.domain.TaskStatus.DOING
            """)
    int submitForReviewIfInProgress(@Param("id") String id,
                                    @Param("expectedVersion") long expectedVersion,
                                    @Param("actor") String actor,
                                    @Param("now") Instant now);

    /** REVIEW -> DONE (approved) or DOING (rejected), keeping every other field untouched. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update TaskEntity t
               set t.status = :status,
                   t.version = t.version + 1,
                   t.updatedBy = :actor,
                   t.updatedAt = :now
             where t.id = :id
               and t.version = :expectedVersion
               and t.status = com.example.netboard.domain.TaskStatus.REVIEW
            """)
    int reviewIfInReview(@Param("id") String id,
                         @Param("expectedVersion") long expectedVersion,
                         @Param("status") TaskStatus status,
                         @Param("actor") String actor,
                         @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from TaskEntity t where t.id = :id and t.version = :expectedVersion")
    int deleteIfVersionMatches(@Param("id") String id, @Param("expectedVersion") long expectedVersion);
}