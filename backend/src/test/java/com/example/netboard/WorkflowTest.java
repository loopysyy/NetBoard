package com.example.netboard;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Task workflow: admin creates a TODO task, a member claims it (DOING), submits it at 100%
 * (REVIEW), and an admin approves (DONE) or rejects it back to DOING.
 */
class WorkflowTest extends ApiTestSupport {

    @Test
    void memberClaimsUnassignedTodoTask() throws Exception {
        String member = memberToken();
        String taskId = createTask(adminToken(), "待认领任务");
        assertThat(currentBoardSeq()).isEqualTo(1);

        mvc.perform(post("/api/tasks/" + taskId + "/claim?expectedVersion=1")
                        .header("Authorization", bearer(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.status").value("DOING"))
                .andExpect(jsonPath("$.task.assignee").value(MEMBER_NICKNAME))
                .andExpect(jsonPath("$.task.assigneeUserId").value(memberId))
                .andExpect(jsonPath("$.task.version").value(2))
                .andExpect(jsonPath("$.task.updatedBy").value(MEMBER_NICKNAME))
                .andExpect(jsonPath("$.boardSeq").value(2));

        assertThat(auditCount("TASK_CLAIMED", taskId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select actor from audit_log where event_type = ? and task_id = ?",
                String.class, "TASK_CLAIMED", taskId)).isEqualTo(MEMBER_NICKNAME);
    }

    @Test
    void secondMemberCannotClaimAlreadyClaimedTask() throws Exception {
        String first = memberToken();
        String second = member2Token();
        String taskId = createTask(adminToken(), "抢单任务");
        mvc.perform(post("/api/tasks/" + taskId + "/claim?expectedVersion=1")
                        .header("Authorization", bearer(first)))
                .andExpect(status().isOk());

        // Stale version from the losing member: either version conflict or state conflict is valid.
        MvcResult stale = mvc.perform(post("/api/tasks/" + taskId + "/claim?expectedVersion=1")
                        .header("Authorization", bearer(second)))
                .andExpect(status().isConflict())
                .andReturn();
        JsonNode staleBody = objectMapper.readTree(stale.getResponse().getContentAsString());
        assertThat(staleBody.path("code").asText()).isIn("VERSION_CONFLICT", "TASK_STATE_INVALID");
        assertThat(staleBody.path("details").path("currentTask").path("version").asLong()).isEqualTo(2);

        // Even at the current version the task is no longer claimable.
        mvc.perform(post("/api/tasks/" + taskId + "/claim?expectedVersion=2")
                        .header("Authorization", bearer(second)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_STATE_INVALID"))
                .andExpect(jsonPath("$.details.currentTask.status").value("DOING"));
    }

    @Test
    void adminCannotClaimTasks() throws Exception {
        String taskId = createTask(adminToken(), "管理员不能抢单");

        mvc.perform(post("/api/tasks/" + taskId + "/claim?expectedVersion=1")
                        .header("Authorization", bearer(adminToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void submitRequiresFullProgressAndMovesTaskToReview() throws Exception {
        String member = memberToken();
        String taskId = createTaskWithState(adminToken(), "提交审核任务", "DOING", memberId, 60);

        mvc.perform(post("/api/tasks/" + taskId + "/submit?expectedVersion=1")
                        .header("Authorization", bearer(member)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.fields.progress").isNotEmpty());

        // The assignee completes the remaining progress, then submits.
        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(member))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", 1, "changes", Map.of("progress", 100)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.progress").value(100));

        mvc.perform(post("/api/tasks/" + taskId + "/submit?expectedVersion=2")
                        .header("Authorization", bearer(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.status").value("REVIEW"))
                .andExpect(jsonPath("$.task.progress").value(100))
                .andExpect(jsonPath("$.task.version").value(3))
                .andExpect(jsonPath("$.boardSeq").value(3));

        assertThat(auditCount("TASK_SUBMITTED", taskId)).isEqualTo(1);
    }

    @Test
    void nonAssigneeCannotSubmitTask() throws Exception {
        String taskId = createTaskWithState(adminToken(), "别人负责的任务", "DOING", member2Id, 100);

        mvc.perform(post("/api/tasks/" + taskId + "/submit?expectedVersion=1")
                        .header("Authorization", bearer(memberToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void memberCannotReviewTasks() throws Exception {
        String taskId = createTaskWithState(adminToken(), "等待审核任务", "REVIEW", memberId, 100);

        mvc.perform(post("/api/tasks/" + taskId + "/review")
                        .header("Authorization", bearer(memberToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reviewBody(1, true, null))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminRejectionReturnsTaskToDoingAndStoresComment() throws Exception {
        String member = memberToken();
        String taskId = createTaskWithState(adminToken(), "打回任务", "REVIEW", memberId, 100);

        mvc.perform(post("/api/tasks/" + taskId + "/review")
                        .header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reviewBody(1, false, "请补充测试"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.status").value("DOING"))
                .andExpect(jsonPath("$.task.version").value(2))
                .andExpect(jsonPath("$.task.commentCount").value(1))
                .andExpect(jsonPath("$.boardSeq").value(2));

        // The rejection reason is visible to the assignee as a normal comment.
        mvc.perform(get("/api/tasks/" + taskId + "/comments")
                        .header("Authorization", bearer(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].content").value("请补充测试"))
                .andExpect(jsonPath("$.items[0].author").value(ADMIN_NICKNAME));

        assertThat(auditCount("TASK_REJECTED", taskId)).isEqualTo(1);
    }

    @Test
    void adminApprovalMovesTaskToDone() throws Exception {
        String taskId = createTaskWithState(adminToken(), "通过任务", "REVIEW", memberId, 100);

        mvc.perform(post("/api/tasks/" + taskId + "/review")
                        .header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reviewBody(1, true, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.status").value("DONE"))
                .andExpect(jsonPath("$.task.version").value(2))
                .andExpect(jsonPath("$.task.updatedBy").value(ADMIN_NICKNAME))
                .andExpect(jsonPath("$.boardSeq").value(2));

        assertThat(auditCount("TASK_APPROVED", taskId)).isEqualTo(1);
    }

    @Test
    void memberPatchCannotChangeStatus() throws Exception {
        String member = memberToken();
        String taskId = createTask(adminToken(), "禁止绕过流程", memberId);

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(member))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", 1, "changes",
                                Map.of("status", "DOING", "progress", 50)))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FIELD_FORBIDDEN"))
                .andExpect(jsonPath("$.details.fields", hasItem("status")));

        JsonNode current = getTaskJson(member, taskId);
        assertThat(current.path("status").asText()).isEqualTo("TODO");
        assertThat(current.path("progress").asInt()).isZero();
        assertThat(current.path("version").asLong()).isEqualTo(1);
    }

    private Map<String, Object> reviewBody(long expectedVersion, boolean approved, String comment) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("expectedVersion", expectedVersion);
        body.put("approved", approved);
        if (comment != null) {
            body.put("comment", comment);
        }
        return body;
    }

    private String createTaskWithState(String token, String title, String status,
                                       String assigneeUserId, int progress) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("status", status);
        body.put("assigneeUserId", assigneeUserId);
        body.put("progress", progress);
        MvcResult result = mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("task").path("id").asText();
    }

    private long auditCount(String eventType, String taskId) {
        Long count = jdbcTemplate.queryForObject(
                "select count(*) from audit_log where event_type = ? and task_id = ?",
                Long.class, eventType, taskId);
        return count == null ? 0L : count;
    }
}