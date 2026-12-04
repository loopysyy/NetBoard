package com.example.netboard;

import com.example.netboard.domain.UserEntity;
import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;
import com.example.netboard.repository.UserRepository;
import com.example.netboard.security.AuthRateLimiter;
import com.example.netboard.security.SessionInfo;
import com.example.netboard.security.SessionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared fixture for the account-based v2 API.
 *
 * <p>Every test starts from a clean board with one ACTIVE ADMIN ({@code admin}) and one ACTIVE
 * MEMBER ({@code member}), both seeded directly through the repository with BCrypt hashes. The
 * properties are pinned here as well as in {@code application-test.yml} so a developer's
 * environment variables can never change what the tests assert.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "netboard.join-code=TEST-JOIN-CODE-2025",
        "netboard.admin-username=admin",
        "netboard.admin-password=AdminPass123!"
})
abstract class ApiTestSupport {

    protected static final String JOIN_CODE = "TEST-JOIN-CODE-2025";
    protected static final String ADMIN_USERNAME = "admin";
    protected static final String ADMIN_PASSWORD = "AdminPass123!";
    protected static final String ADMIN_NICKNAME = "管理员";
    protected static final String MEMBER_USERNAME = "member";
    protected static final String MEMBER_PASSWORD = "MemberPass123!";
    protected static final String MEMBER_NICKNAME = "成员甲";
    protected static final String MEMBER2_USERNAME = "member2";
    protected static final String MEMBER2_PASSWORD = "MemberPass123!";
    protected static final String MEMBER2_NICKNAME = "成员乙";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected SessionService sessionService;

    @Autowired
    protected AuthRateLimiter authRateLimiter;

    protected String adminId;
    protected String memberId;
    protected String member2Id;

    @BeforeEach
    void resetDatabase() throws Exception {
        for (SessionInfo session : sessionService.activeSessions()) {
            sessionService.revoke(session.token());
        }
        authRateLimiter.reset();

        jdbcTemplate.update("DELETE FROM comments");
        jdbcTemplate.update("DELETE FROM tasks");
        jdbcTemplate.update("DELETE FROM audit_log");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("UPDATE board_state SET board_seq = 0 WHERE id = 1");

        adminId = seedUser(ADMIN_USERNAME, ADMIN_NICKNAME, UserRole.ADMIN, UserStatus.ACTIVE, ADMIN_PASSWORD);
        memberId = seedUser(MEMBER_USERNAME, MEMBER_NICKNAME, UserRole.MEMBER, UserStatus.ACTIVE, MEMBER_PASSWORD);
        member2Id = seedUser(MEMBER2_USERNAME, MEMBER2_NICKNAME, UserRole.MEMBER, UserStatus.ACTIVE, MEMBER2_PASSWORD);
    }

    protected String seedUser(String username, String nickname, UserRole role, UserStatus status,
                              String rawPassword) {
        return seedUser(username, nickname, role, status, rawPassword, Instant.now());
    }

    protected String seedUser(String username, String nickname, UserRole role, UserStatus status,
                              String rawPassword, Instant createdAt) {
        String id = UUID.randomUUID().toString();
        UserEntity user = new UserEntity(id, username, passwordEncoder.encode(rawPassword), nickname,
                role, status, createdAt, createdAt);
        if (status == UserStatus.ACTIVE) {
            user.setApprovedAt(createdAt);
            user.setApprovedBy("system");
        }
        userRepository.saveAndFlush(user);
        return id;
    }

    protected String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    protected String login(String username, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("token").asText();
    }

    protected String adminToken() throws Exception {
        return login(ADMIN_USERNAME, ADMIN_PASSWORD);
    }

    protected String memberToken() throws Exception {
        return login(MEMBER_USERNAME, MEMBER_PASSWORD);
    }

    protected String member2Token() throws Exception {
        return login(MEMBER2_USERNAME, MEMBER2_PASSWORD);
    }

    protected Map<String, Object> registerRequest(String username, String nickname, String joinCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", "Passw0rd!23");
        body.put("nickname", nickname);
        body.put("joinCode", joinCode);
        return body;
    }

    protected ResultActions register(Map<String, Object> body) throws Exception {
        return mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(body)));
    }

    protected ResultActions registerFrom(String remoteAddr, Map<String, Object> body) throws Exception {
        return mvc.perform(post("/api/auth/register")
                .with(request -> {
                    request.setRemoteAddr(remoteAddr);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(body)));
    }

    protected String registerActiveUser(String username, String nickname) throws Exception {
        MvcResult result = register(registerRequest(username, nickname, JOIN_CODE))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        String userId = node.path("user").path("id").asText();
        mvc.perform(post("/api/admin/users/" + userId + "/approve")
                        .header("Authorization", bearer(adminToken())))
                .andExpect(status().isOk());
        return userId;
    }

    protected String createTask(String token, String title) throws Exception {
        return createTask(token, title, null);
    }

    protected String createTask(String token, String title, String assigneeUserId) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        if (assigneeUserId != null) {
            body.put("assigneeUserId", assigneeUserId);
        }
        MvcResult result = mvc.perform(post("/api/tasks")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.task.title").value(title))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("task").path("id").asText();
    }

    protected String bearer(String token) {
        return "Bearer " + token;
    }

    protected JsonNode getTaskJson(String token, String taskId) throws Exception {
        MvcResult result = mvc.perform(get("/api/tasks/" + taskId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    protected long currentBoardSeq() throws Exception {
        MvcResult result = mvc.perform(get("/api/tasks")
                        .header("Authorization", bearer(adminToken())))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("boardSeq").asLong();
    }

    protected List<String> noTags() {
        return List.of();
    }
}