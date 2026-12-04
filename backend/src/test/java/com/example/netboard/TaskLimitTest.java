package com.example.netboard;

import com.example.netboard.domain.UserEntity;
import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;
import com.example.netboard.repository.UserRepository;
import com.example.netboard.security.AuthRateLimiter;
import com.example.netboard.security.SessionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The board task cap is a service-level rule, exercised with a tiny limit. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "netboard.join-code=TEST-JOIN-CODE-2025",
        "netboard.admin-username=admin",
        "netboard.admin-password=AdminPass123!",
        "netboard.max-tasks=3"
})
class TaskLimitTest {

    private static final String ADMIN_PASSWORD = "AdminPass123!";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private AuthRateLimiter authRateLimiter;

    private String adminId;

    @BeforeEach
    void resetDatabase() {
        for (var session : sessionService.activeSessions()) {
            sessionService.revoke(session.token());
        }
        authRateLimiter.reset();
        jdbcTemplate.update("DELETE FROM comments");
        jdbcTemplate.update("DELETE FROM tasks");
        jdbcTemplate.update("DELETE FROM audit_log");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("UPDATE board_state SET board_seq = 0 WHERE id = 1");

        Instant now = Instant.now();
        adminId = UUID.randomUUID().toString();
        UserEntity admin = new UserEntity(adminId, "admin", passwordEncoder.encode(ADMIN_PASSWORD),
                "管理员", UserRole.ADMIN, UserStatus.ACTIVE, now, now);
        admin.setApprovedAt(now);
        admin.setApprovedBy("system");
        userRepository.saveAndFlush(admin);
    }

    @Test
    void fourthTaskIsRejected() throws Exception {
        String token = login();
        for (int i = 1; i <= 3; i++) {
            mvc.perform(post("/api/tasks")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("title", "任务" + i))))
                    .andExpect(status().isCreated());
        }

        mvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", "第四个任务"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_LIMIT_REACHED"))
                .andExpect(jsonPath("$.details.limit").value(3));
    }

    private String login() throws Exception {
        var result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", "admin", "password", ADMIN_PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("token").asText();
    }
}