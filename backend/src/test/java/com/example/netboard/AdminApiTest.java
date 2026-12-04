package com.example.netboard;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Back-office endpoints: overview counters, account review/lifecycle and settings masking. */
class AdminApiTest extends ApiTestSupport {

    @Test
    void overviewCountsReflectBoardState() throws Exception {
        createTask(adminToken(), "统计任务", memberId);

        mvc.perform(get("/api/admin/overview")
                        .header("Authorization", bearer(adminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usersTotal").value(3))
                .andExpect(jsonPath("$.membersActive").value(2))
                .andExpect(jsonPath("$.pendingUsers").value(0))
                .andExpect(jsonPath("$.tasksTotal").value(1))
                .andExpect(jsonPath("$.tasksByStatus.TODO").value(1))
                .andExpect(jsonPath("$.tasksByStatus.DONE").value(0))
                .andExpect(jsonPath("$.overdueTasks").value(0))
                .andExpect(jsonPath("$.boardSeq").value(1))
                .andExpect(jsonPath("$.onlineSessions").isNumber())
                .andExpect(jsonPath("$.recentAudit.length()").value(1))
                .andExpect(jsonPath("$.recentAudit[0].type").value("TASK_CREATED"));
    }

    @Test
    void userListSupportsFiltersAndCounters() throws Exception {
        createTask(adminToken(), "成员甲的任务", memberId);
        register(registerRequest("waiting1", "等待审核", JOIN_CODE)).andExpect(status().isCreated());

        String token = adminToken();
        mvc.perform(get("/api/admin/users?status=ACTIVE")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(3));

        mvc.perform(get("/api/admin/users?status=PENDING")
                        .header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].username").value("waiting1"))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"));

        mvc.perform(get("/api/admin/users?role=ADMIN")
                        .header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].username").value(ADMIN_USERNAME));

        mvc.perform(get("/api/admin/users?q=MEMBER2")
                        .header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].username").value(MEMBER2_USERNAME));

        login(MEMBER_USERNAME, MEMBER_PASSWORD);
        mvc.perform(get("/api/admin/users?q=member")
                        .header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.items[0].username").value(MEMBER_USERNAME))
                .andExpect(jsonPath("$.items[0].taskCount").value(1))
                .andExpect(jsonPath("$.items[0].online").value(true));

        mvc.perform(get("/api/admin/users?status=NOPE")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void adminCanPromoteMemberToAdmin() throws Exception {
        mvc.perform(patch("/api/admin/users/" + memberId)
                        .header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        String token = login(MEMBER_USERNAME, MEMBER_PASSWORD);
        mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", "新管理员建的任务"))))
                .andExpect(status().isCreated());
    }

    @Test
    void adminCanDisableAndReenableAccount() throws Exception {
        String memberSession = memberToken();
        mvc.perform(patch("/api/admin/users/" + memberId)
                        .header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));

        // Disabling revokes live sessions.
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(memberSession)))
                .andExpect(status().isUnauthorized());

        mvc.perform(patch("/api/admin/users/" + memberId)
                        .header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "ACTIVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mvc.perform(get("/api/auth/me")
                        .header("Authorization", bearer(login(MEMBER_USERNAME, MEMBER_PASSWORD))))
                .andExpect(status().isOk());
    }

    @Test
    void lastAdminCannotBeDisabled() throws Exception {
        mvc.perform(patch("/api/admin/users/" + adminId)
                        .header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));
    }

    @Test
    void adminCannotDowngradeItselfWhileAnotherAdminExists() throws Exception {
        seedUser("admin2", "管理员二号", com.example.netboard.domain.UserRole.ADMIN,
                com.example.netboard.domain.UserStatus.ACTIVE, "AdminPass456!");

        mvc.perform(patch("/api/admin/users/" + adminId)
                        .header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MEMBER"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_ACTION_FORBIDDEN"));
    }

    @Test
    void settingsMaskJoinCodeAndNeverExposeSecrets() throws Exception {
        MvcResult result = mvc.perform(get("/api/admin/settings")
                        .header("Authorization", bearer(adminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joinCodeMasked").value("TEST****2025"))
                .andExpect(jsonPath("$.maxComments").value(500))
                .andExpect(jsonPath("$.database").value("MySQL 8.4"))
                .andExpect(jsonPath("$.version").value("1.0.0"))
                .andExpect(jsonPath("$.allowedOrigins").isArray())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(body)
                .doesNotContain("TEST-JOIN-CODE-2025")
                .doesNotContain("DB_PASSWORD")
                .doesNotContain("password");
    }

    @Test
    void auditLimitIsHonoured() throws Exception {
        String token = adminToken();
        createTask(token, "审计一");
        createTask(token, "审计二");

        mvc.perform(get("/api/admin/audit?limit=1")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].taskTitle").value("审计二"));

        mvc.perform(get("/api/admin/audit")
                        .header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.items.length()").value(2));
    }

    @Test
    void adminEndpointsRequireAdminRole() throws Exception {
        mvc.perform(get("/api/admin/overview")
                        .header("Authorization", bearer(memberToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/admin/settings"))
                .andExpect(status().isUnauthorized());
    }
}