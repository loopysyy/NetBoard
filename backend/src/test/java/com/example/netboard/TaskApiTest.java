package com.example.netboard;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Task CRUD as an administrator, including the v2 fields and audit trail. */
class TaskApiTest extends ApiTestSupport {

    @Test
    void createListAndGetTask() throws Exception {
        String token = adminToken();
        MvcResult created = mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", "数据库迁移", "description", "写 V3 脚本"))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("/api/tasks/")))
                .andExpect(jsonPath("$.task.progress").value(0))
                .andExpect(jsonPath("$.task.tags").isArray())
                .andExpect(jsonPath("$.task.tags.length()").value(0))
                .andExpect(jsonPath("$.task.commentCount").value(0))
                .andExpect(jsonPath("$.task.assigneeUserId").doesNotExist())
                .andExpect(jsonPath("$.boardSeq").value(1))
                .andReturn();
        String taskId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("task").path("id").asText();

        mvc.perform(get("/api/tasks").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks.length()").value(1))
                .andExpect(jsonPath("$.tasks[0].id").value(taskId))
                .andExpect(jsonPath("$.boardSeq").value(1));

        mvc.perform(get("/api/tasks/" + taskId).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("数据库迁移"))
                .andExpect(jsonPath("$.status").value("TODO"))
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void createWithAssigneeTagsAndProgress() throws Exception {
        String token = adminToken();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", "联调接口");
        body.put("assigneeUserId", memberId);
        body.put("progress", 40);
        body.put("tags", List.of("后端", "接口"));

        mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.task.assignee").value(MEMBER_NICKNAME))
                .andExpect(jsonPath("$.task.assigneeUserId").value(memberId))
                .andExpect(jsonPath("$.task.progress").value(40))
                .andExpect(jsonPath("$.task.tags[0]").value("后端"))
                .andExpect(jsonPath("$.task.tags[1]").value("接口"));
    }

    @Test
    void createRejectsInvalidAssigneeTagsAndProgress() throws Exception {
        String token = adminToken();

        Map<String, Object> badAssignee = new LinkedHashMap<>();
        badAssignee.put("title", "坏指派人");
        badAssignee.put("assigneeUserId", "not-a-user");
        mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(badAssignee)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.fields.assigneeUserId").isNotEmpty());

        Map<String, Object> tooManyTags = new LinkedHashMap<>();
        tooManyTags.put("title", "标签太多");
        tooManyTags.put("tags", List.of("a", "b", "c", "d", "e", "f"));
        mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(tooManyTags)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.fields.tags").isNotEmpty());

        Map<String, Object> commaTag = new LinkedHashMap<>();
        commaTag.put("title", "逗号标签");
        commaTag.put("tags", List.of("a,b"));
        mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(commaTag)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.fields.tags").isNotEmpty());

        Map<String, Object> badProgress = new LinkedHashMap<>();
        badProgress.put("title", "进度越界");
        badProgress.put("progress", 101);
        mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(badProgress)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void patchUpdatesFieldsAndClearsAssignee() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "待改任务", memberId);
        JsonNode current = getTaskJson(token, taskId);
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("title", "改好标题");
        changes.put("status", "DOING");
        changes.put("priority", "HIGH");
        changes.put("progress", 60);
        changes.put("assigneeUserId", null);
        changes.put("tags", List.of("紧急"));

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", current.path("version").asLong(),
                                "changes", changes))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.title").value("改好标题"))
                .andExpect(jsonPath("$.task.status").value("DOING"))
                .andExpect(jsonPath("$.task.priority").value("HIGH"))
                .andExpect(jsonPath("$.task.progress").value(60))
                .andExpect(jsonPath("$.task.tags[0]").value("紧急"))
                .andExpect(jsonPath("$.task.assignee").doesNotExist())
                .andExpect(jsonPath("$.task.assigneeUserId").doesNotExist())
                .andExpect(jsonPath("$.task.version").value(2))
                .andExpect(jsonPath("$.boardSeq").value(2));

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", 2, "changes", Map.of()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void staleVersionIsRejectedWithCurrentTask() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "版本冲突任务");

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", 1, "changes", Map.of("title", "第一次")))))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", 1, "changes", Map.of("title", "过期修改")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"))
                .andExpect(jsonPath("$.details.currentTask.version").value(2));
    }

    @Test
    void deleteRequiresExpectedVersion() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "待删除任务");

        mvc.perform(delete("/api/tasks/" + taskId + "?expectedVersion=99")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        mvc.perform(delete("/api/tasks/" + taskId + "?expectedVersion=1")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/tasks/" + taskId).header("Authorization", bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TASK_NOT_FOUND"));
    }

    @Test
    void boardSeqIncrementsAndAuditRecordsTaskMetadata() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "审计任务");
        JsonNode current = getTaskJson(token, taskId);
        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", current.path("version").asLong(),
                                "changes", Map.of("progress", 10)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boardSeq").value(2));

        mvc.perform(get("/api/admin/audit")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].type").value("TASK_UPDATED"))
                .andExpect(jsonPath("$.items[0].taskTitle").value("审计任务"))
                .andExpect(jsonPath("$.items[0].actorRole").value("ADMIN"))
                .andExpect(jsonPath("$.items[1].type").value("TASK_CREATED"));
    }

    @Test
    void taskLimitIsEnforced() throws Exception {
        String token = adminToken();
        createTask(token, "任务一");
        createTask(token, "任务二");
        mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", "第三任务"))))
                .andExpect(status().isCreated());
    }

    @Test
    void taskResponseCarriesCommentCountWithoutVersionChange() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "评论计数任务", memberId);
        String memberToken = memberToken();
        mvc.perform(post("/api/tasks/" + taskId + "/comments")
                        .header("Authorization", bearer(memberToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "我来处理"))))
                .andExpect(status().isCreated());

        JsonNode task = getTaskJson(token, taskId);
        org.assertj.core.api.Assertions.assertThat(task.path("commentCount").asLong()).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(task.path("version").asLong()).isEqualTo(1);
    }
}