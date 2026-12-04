package com.example.netboard;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Server-side RBAC: MEMBER may only update progress of tasks assigned to them. */
class TaskRbacTest extends ApiTestSupport {

    @Test
    void memberCannotCreateOrDeleteTasks() throws Exception {
        String token = memberToken();

        mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", "成员想建任务"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        String taskId = createTask(adminToken(), "管理员任务", memberId);
        mvc.perform(delete("/api/tasks/" + taskId + "?expectedVersion=1")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void memberUpdatesProgressOfOwnTask() throws Exception {
        String token = memberToken();
        String taskId = createTask(adminToken(), "我的任务", memberId);
        JsonNode current = getTaskJson(token, taskId);

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", current.path("version").asLong(),
                                "changes", Map.of("progress", 50)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.status").value("TODO"))
                .andExpect(jsonPath("$.task.progress").value(50))
                .andExpect(jsonPath("$.task.updatedBy").value(MEMBER_NICKNAME))
                .andExpect(jsonPath("$.boardSeq").value(2));
    }

    @Test
    void memberCannotChangeForbiddenFields() throws Exception {
        String token = memberToken();
        String taskId = createTask(adminToken(), "我的任务", memberId);
        JsonNode current = getTaskJson(token, taskId);
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", "DONE");
        changes.put("title", "偷偷改标题");

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", current.path("version").asLong(),
                                "changes", changes))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FIELD_FORBIDDEN"))
                .andExpect(jsonPath("$.details.fields[0]").value("title"));

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", current.path("version").asLong(),
                                "changes", Map.of("assigneeUserId", member2Id)))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FIELD_FORBIDDEN"))
                .andExpect(jsonPath("$.details.fields[0]").value("assigneeUserId"));

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", current.path("version").asLong(),
                                "changes", Map.of("tags", java.util.List.of("x"))))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FIELD_FORBIDDEN"));
    }

    @Test
    void memberCannotUpdateSomeoneElsesTask() throws Exception {
        String token = memberToken();
        String otherTask = createTask(adminToken(), "别人的任务", member2Id);
        JsonNode current = getTaskJson(token, otherTask);

        mvc.perform(patch("/api/tasks/" + otherTask)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", current.path("version").asLong(),
                                "changes", Map.of("progress", 10)))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        String unassigned = createTask(adminToken(), "没人认领的任务");
        JsonNode unassignedJson = getTaskJson(token, unassigned);
        mvc.perform(patch("/api/tasks/" + unassigned)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", unassignedJson.path("version").asLong(),
                                "changes", Map.of("progress", 10)))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void memberCannotReachAdminApi() throws Exception {
        mvc.perform(post("/api/admin/users/" + member2Id + "/approve")
                        .header("Authorization", bearer(memberToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminCanUpdateAnyTaskField() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "管理员任意改", memberId);
        JsonNode current = getTaskJson(token, taskId);

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", current.path("version").asLong(),
                                "changes", Map.of("title", "管理员改名", "assigneeUserId", member2Id)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.title").value("管理员改名"))
                .andExpect(jsonPath("$.task.assignee").value(MEMBER2_NICKNAME))
                .andExpect(jsonPath("$.task.assigneeUserId").value(member2Id));
    }

    @Test
    void memberUpdateOfOwnTaskStillHonoursVersion() throws Exception {
        String token = memberToken();
        String taskId = createTask(adminToken(), "版本检查", memberId);

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", 1, "changes", Map.of("progress", 100)))))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("expectedVersion", 1, "changes", Map.of("progress", 50)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
    }
}