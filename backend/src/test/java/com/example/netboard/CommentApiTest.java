package com.example.netboard;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Comments are task-scoped, permission-checked and never advance version/boardSeq. */
class CommentApiTest extends ApiTestSupport {

    @Test
    void memberCommentsOwnTaskWithoutTouchingVersionOrBoardSeq() throws Exception {
        String token = memberToken();
        String taskId = createTask(adminToken(), "评论目标任务", memberId);
        long boardSeqBefore = currentBoardSeq();
        JsonNode before = getTaskJson(token, taskId);

        mvc.perform(post("/api/tasks/" + taskId + "/comments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "已开始处理"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskId").value(taskId))
                .andExpect(jsonPath("$.author").value(MEMBER_NICKNAME))
                .andExpect(jsonPath("$.userId").value(memberId))
                .andExpect(jsonPath("$.content").value("已开始处理"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        mvc.perform(get("/api/tasks/" + taskId + "/comments")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].author").value(MEMBER_NICKNAME));

        JsonNode after = getTaskJson(token, taskId);
        org.assertj.core.api.Assertions.assertThat(after.path("version").asLong())
                .isEqualTo(before.path("version").asLong());
        org.assertj.core.api.Assertions.assertThat(after.path("commentCount").asLong()).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(currentBoardSeq()).isEqualTo(boardSeqBefore);
    }

    @Test
    void memberCannotCommentOnTasksNotAssignedToThem() throws Exception {
        String token = memberToken();
        String otherTask = createTask(adminToken(), "别人的任务", member2Id);
        String unassigned = createTask(adminToken(), "无人任务");

        mvc.perform(post("/api/tasks/" + otherTask + "/comments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "偷偷评论"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mvc.perform(get("/api/tasks/" + unassigned + "/comments")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanCommentOnAnyTask() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "管理员评论", member2Id);
        mvc.perform(post("/api/tasks/" + taskId + "/comments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "请尽快处理"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author").value(ADMIN_NICKNAME));
    }

    @Test
    void commentContentIsValidated() throws Exception {
        String token = memberToken();
        String taskId = createTask(adminToken(), "校验评论", memberId);

        mvc.perform(post("/api/tasks/" + taskId + "/comments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "   "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.fields.content").isNotEmpty());

        mvc.perform(post("/api/tasks/" + taskId + "/comments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "x".repeat(501)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.fields.content").isNotEmpty());

        mvc.perform(post("/api/tasks/" + taskId + "/comments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "x".repeat(500)))))
                .andExpect(status().isCreated());
    }

    @Test
    void commentsOnMissingTaskAre404() throws Exception {
        MvcResult result = mvc.perform(post("/api/tasks/does-not-exist/comments")
                        .header("Authorization", bearer(memberToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "无任务"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TASK_NOT_FOUND"))
                .andReturn();
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getContentAsString())
                .contains("TASK_NOT_FOUND");
    }
}