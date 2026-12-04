package com.example.netboard;

import com.example.netboard.domain.UserEntity;
import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;
import com.example.netboard.repository.UserRepository;
import com.example.netboard.security.AuthRateLimiter;
import com.example.netboard.security.SessionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Real WebSocket handshake against the account-based protocol. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "netboard.join-code=TEST-JOIN-CODE-2025",
        "netboard.admin-username=admin",
        "netboard.admin-password=AdminPass123!"
})
class WebSocketIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String ADMIN_PASSWORD = "AdminPass123!";
    private static final String MEMBER_PASSWORD = "MemberPass123!";

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate rest;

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
    private String memberId;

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

        adminId = seed("admin", "管理员", UserRole.ADMIN, ADMIN_PASSWORD);
        memberId = seed("member", "成员甲", UserRole.MEMBER, MEMBER_PASSWORD);
    }

    private String seed(String username, String nickname, UserRole role, String rawPassword) {
        Instant now = Instant.now();
        String id = UUID.randomUUID().toString();
        UserEntity user = new UserEntity(id, username, passwordEncoder.encode(rawPassword), nickname,
                role, UserStatus.ACTIVE, now, now);
        user.setApprovedAt(now);
        user.setApprovedBy("system");
        userRepository.saveAndFlush(user);
        return id;
    }

    @Test
    void authOkCarriesRoleAndTaskEventsUseFullPayload() throws Exception {
        String token = login("admin", ADMIN_PASSWORD);
        Listener listener = new Listener();
        WebSocket socket = connect(listener);
        send(socket, MAPPER.writeValueAsString(Map.of("type", "AUTH", "token", token)));

        String authOk = listener.awaitType("AUTH_OK");
        JsonNode authPayload = MAPPER.readTree(authOk).path("payload");
        assertThat(authPayload.path("nickname").asText()).isEqualTo("管理员");
        assertThat(authPayload.path("role").asText()).isEqualTo("ADMIN");
        assertThat(authPayload.path("boardSeq").asLong()).isZero();

        String firstTaskId = createTask(token, "WS 任务一");
        JsonNode created = MAPPER.readTree(listener.awaitType("TASK_CREATED"));
        assertThat(created.path("boardSeq").asLong()).isEqualTo(1);
        assertThat(created.path("payload").path("task").path("id").asText()).isEqualTo(firstTaskId);
        assertThat(created.path("payload").path("task").path("progress").asInt()).isZero();
        assertThat(created.path("payload").path("task").path("tags").isArray()).isTrue();

        send(socket, MAPPER.writeValueAsString(Map.of("type", "PING")));
        assertThat(listener.awaitType("PONG")).isNotBlank();

        createTask(token, "WS 任务二");
        JsonNode second = MAPPER.readTree(listener.awaitType("TASK_CREATED"));
        assertThat(second.path("boardSeq").asLong()).isEqualTo(2);
        socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
    }

    @Test
    void presenceIncludesRole() throws Exception {
        String memberToken = login("member", MEMBER_PASSWORD);
        Listener listener = new Listener();
        WebSocket socket = connect(listener);
        send(socket, MAPPER.writeValueAsString(Map.of("type", "AUTH", "token", memberToken)));
        JsonNode authOk = MAPPER.readTree(listener.awaitType("AUTH_OK")).path("payload");
        assertThat(authOk.path("role").asText()).isEqualTo("MEMBER");

        ResponseEntity<String> presence = getWithToken("/api/presence", login("admin", ADMIN_PASSWORD));
        assertThat(presence.getStatusCode().value()).isEqualTo(200);
        JsonNode members = objectMapper.readTree(presence.getBody()).path("members");
        assertThat(members.isArray()).isTrue();
        List<String> roles = new ArrayList<>();
        members.forEach(member -> roles.add(member.path("role").asText()));
        assertThat(roles).contains("MEMBER");
        socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
    }

    @Test
    void malformedFirstFrameClosesWith4400() throws Exception {
        Listener listener = new Listener();
        WebSocket socket = connect(listener);
        send(socket, "this is not json");
        assertThat(listener.awaitClose()).isEqualTo(4400);
    }

    @Test
    void wrongTokenClosesWith4401() throws Exception {
        Listener listener = new Listener();
        WebSocket socket = connect(listener);
        send(socket, MAPPER.writeValueAsString(Map.of("type", "AUTH", "token", "bogus-token")));
        assertThat(listener.awaitClose()).isEqualTo(4401);
    }

    private WebSocket connect(Listener listener) throws Exception {
        return HttpClient.newHttpClient()
                .newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), listener)
                .get(10, TimeUnit.SECONDS);
    }

    private void send(WebSocket socket, String text) {
        socket.sendText(text, true).join();
    }

    private String login(String username, String password) throws Exception {
        ResponseEntity<String> response = rest.exchange("/api/auth/login", HttpMethod.POST,
                jsonEntity(null, Map.of("username", username, "password", password)), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        return objectMapper.readTree(response.getBody()).path("token").asText();
    }

    private String createTask(String token, String title) throws Exception {
        ResponseEntity<String> response = rest.exchange("/api/tasks", HttpMethod.POST,
                jsonEntity(token, Map.of("title", title)), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return objectMapper.readTree(response.getBody()).path("task").path("id").asText();
    }

    private ResponseEntity<String> getWithToken(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    private HttpEntity<Object> jsonEntity(String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return new HttpEntity<>(body, headers);
    }

    private static final class Listener implements WebSocket.Listener {

        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final StringBuilder partial = new StringBuilder();
        private volatile int closeCode = -1;

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                messages.add(partial.toString());
                partial.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closeCode = statusCode;
            return null;
        }

        String awaitType(String type) throws Exception {
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (System.nanoTime() < deadline) {
                String raw = messages.poll(100, TimeUnit.MILLISECONDS);
                if (raw == null) {
                    continue;
                }
                JsonNode node = MAPPER.readTree(raw);
                if (type.equals(node.path("type").asText())) {
                    return raw;
                }
            }
            throw new AssertionError("Timed out waiting for WS message type " + type);
        }

        int awaitClose() throws Exception {
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (System.nanoTime() < deadline && closeCode < 0) {
                Thread.sleep(50);
            }
            return closeCode;
        }
    }
}