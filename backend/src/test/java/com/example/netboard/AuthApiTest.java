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

/** Registration, review, login and self-service account flows. */
class AuthApiTest extends ApiTestSupport {

    @Test
    void registerCreatesPendingMemberWithoutPasswordHash() throws Exception {
        register(registerRequest("newuser", "新同学", JOIN_CODE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.username").value("newuser"))
                .andExpect(jsonPath("$.user.nickname").value("新同学"))
                .andExpect(jsonPath("$.user.role").value("MEMBER"))
                .andExpect(jsonPath("$.user.status").value("PENDING"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.user.id").isNotEmpty());
    }

    @Test
    void registerRejectsWrongJoinCode() throws Exception {
        register(registerRequest("newuser", "新同学", "WRONG-CODE"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_JOIN_CODE"));
    }

    @Test
    void registerValidatesFields() throws Exception {
        Map<String, Object> badUsername = registerRequest("ab", "新同学", JOIN_CODE);
        register(badUsername)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.fields.username").isNotEmpty());

        Map<String, Object> badNickname = registerRequest("newuser", "a", JOIN_CODE);
        register(badNickname)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.fields.nickname").isNotEmpty());

        Map<String, Object> badEmail = registerRequest("newuser", "新同学", JOIN_CODE);
        badEmail.put("email", "not-an-email");
        register(badEmail)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.fields.email").isNotEmpty());

        Map<String, Object> badPassword = registerRequest("newuser", "新同学", JOIN_CODE);
        badPassword.put("password", "short");
        register(badPassword)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.fields.password").isNotEmpty());
    }

    @Test
    void usernameIsUniqueCaseInsensitively() throws Exception {
        register(registerRequest("NewUser", "新同学", JOIN_CODE))
                .andExpect(status().isCreated());
        register(registerRequest("newuser", "另一位", JOIN_CODE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));

        register(registerRequest("member", "撞名", JOIN_CODE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));
    }

    @Test
    void pendingAccountCannotLoginUntilApproved() throws Exception {
        MvcResult created = register(registerRequest("pending1", "待审核", JOIN_CODE))
                .andExpect(status().isCreated())
                .andReturn();
        String userId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("user").path("id").asText();

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "pending1", "password", "Passw0rd!23"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_PENDING"))
                .andExpect(jsonPath("$.details.status").value("PENDING"));

        mvc.perform(post("/api/admin/users/" + userId + "/approve")
                        .header("Authorization", bearer(adminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.approvedAt").isNotEmpty());

        String token = login("pending1", "Passw0rd!23");
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("pending1"))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void rejectedAccountCannotLogin() throws Exception {
        MvcResult created = register(registerRequest("rejected1", "被拒", JOIN_CODE))
                .andExpect(status().isCreated())
                .andReturn();
        String userId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("user").path("id").asText();

        mvc.perform(post("/api/admin/users/" + userId + "/reject")
                        .header("Authorization", bearer(adminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "rejected1", "password", "Passw0rd!23"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"))
                .andExpect(jsonPath("$.details.status").value("REJECTED"));
    }

    @Test
    void disabledAccountCannotLogin() throws Exception {
        mvc.perform(patch("/api/admin/users/" + memberId)
                        .header("Authorization", bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", MEMBER_USERNAME, "password", MEMBER_PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"))
                .andExpect(jsonPath("$.details.status").value("DISABLED"));
    }

    @Test
    void wrongPasswordAndLogoutFlow() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", MEMBER_USERNAME, "password", "WrongPass123!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        String token = memberToken();
        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mvc.perform(get("/api/tasks"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void profileUpdateAndPasswordChange() throws Exception {
        String token = memberToken();

        mvc.perform(patch("/api/profile")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("nickname", "新昵称", "bio", "爱好后端", "department", "研发部"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("新昵称"))
                .andExpect(jsonPath("$.bio").value("爱好后端"))
                .andExpect(jsonPath("$.department").value("研发部"));

        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.nickname").value("新昵称"));

        mvc.perform(patch("/api/profile")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("nickname", "x"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mvc.perform(post("/api/profile/password")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "WrongPass123!",
                                "newPassword", "BrandNewPass123!"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.fields.currentPassword").isNotEmpty());

        mvc.perform(post("/api/profile/password")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", MEMBER_PASSWORD,
                                "newPassword", "BrandNewPass123!"))))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", MEMBER_USERNAME, "password", MEMBER_PASSWORD))))
                .andExpect(status().isUnauthorized());
        String newToken = login(MEMBER_USERNAME, "BrandNewPass123!");
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(newToken)))
                .andExpect(status().isOk());
    }

    @Test
    void oldJoinEndpointIsGone() throws Exception {
        mvc.perform(post("/api/session/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("nickname", "旧客户端", "joinCode", JOIN_CODE))))
                .andExpect(status().isNotFound());
    }
}