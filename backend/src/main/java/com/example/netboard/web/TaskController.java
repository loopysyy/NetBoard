package com.example.netboard.web;

import com.example.netboard.dto.TaskCreateRequest;
import com.example.netboard.dto.TaskListResponse;
import com.example.netboard.dto.TaskMutationResponse;
import com.example.netboard.dto.TaskResponse;
import com.example.netboard.dto.TaskReviewRequest;
import com.example.netboard.dto.TaskUpdateRequest;
import com.example.netboard.security.AuthInterceptor;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.service.TaskMutationResult;
import com.example.netboard.service.TaskService;
import com.example.netboard.ws.BoardEventHub;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Task REST API. Mutations are committed by {@link TaskService} first and broadcast to WebSocket
 * clients afterwards, so no client can ever observe an event for a rolled-back change.
 * Role/ownership rules are enforced inside the service layer.
 */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;
    private final BoardEventHub hub;

    public TaskController(TaskService taskService, BoardEventHub hub) {
        this.taskService = taskService;
        this.hub = hub;
    }

    @GetMapping
    public TaskListResponse list() {
        return taskService.list();
    }

    @GetMapping("/{id}")
    public TaskResponse get(@PathVariable String id) {
        return taskService.getTask(id);
    }

    @PostMapping
    public ResponseEntity<TaskMutationResponse> create(@Valid @RequestBody TaskCreateRequest request,
                                                       @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        TaskMutationResult result = taskService.create(request, session);
        hub.publishTaskEvent(result);
        return ResponseEntity.created(URI.create("/api/tasks/" + result.taskId()))
                .body(new TaskMutationResponse(result.task(), result.boardSeq()));
    }

    @PatchMapping("/{id}")
    public TaskMutationResponse update(@PathVariable String id,
                                       @Valid @RequestBody TaskUpdateRequest request,
                                       @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        TaskMutationResult result = taskService.update(id, request, session);
        hub.publishTaskEvent(result);
        return new TaskMutationResponse(result.task(), result.boardSeq());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id,
                                       @RequestParam("expectedVersion") long expectedVersion,
                                       @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        TaskMutationResult result = taskService.delete(id, expectedVersion, session);
        hub.publishTaskEvent(result);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    /** MEMBER claims an unassigned TODO task and becomes its assignee. */
    @PostMapping("/{id}/claim")
    public TaskMutationResponse claim(@PathVariable String id,
                                      @RequestParam("expectedVersion") long expectedVersion,
                                      @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        TaskMutationResult result = taskService.claim(id, expectedVersion, session);
        hub.publishTaskEvent(result);
        return new TaskMutationResponse(result.task(), result.boardSeq());
    }

    /** The assignee submits a DOING task at 100% progress for administrator review. */
    @PostMapping("/{id}/submit")
    public TaskMutationResponse submit(@PathVariable String id,
                                       @RequestParam("expectedVersion") long expectedVersion,
                                       @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        TaskMutationResult result = taskService.submit(id, expectedVersion, session);
        hub.publishTaskEvent(result);
        return new TaskMutationResponse(result.task(), result.boardSeq());
    }

    /** ADMIN approves (DONE) or rejects (DOING) a task waiting in REVIEW. */
    @PostMapping("/{id}/review")
    public TaskMutationResponse review(@PathVariable String id,
                                       @Valid @RequestBody TaskReviewRequest request,
                                       @RequestAttribute(AuthInterceptor.SESSION_ATTRIBUTE) SessionInfo session) {
        TaskMutationResult result = taskService.review(id, request.getExpectedVersion(),
                request.getApproved(), request.getComment(), session);
        hub.publishTaskEvent(result);
        return new TaskMutationResponse(result.task(), result.boardSeq());
    }
}