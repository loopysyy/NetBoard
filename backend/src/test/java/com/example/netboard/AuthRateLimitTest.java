package com.example.netboard;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Failed registration attempts consume quota; the 11th attempt inside a minute is throttled. */
class AuthRateLimitTest extends ApiTestSupport {

    @Test
    void wrongJoinCodeAttemptsAreThrottledPerIp() throws Exception {
        String ip = "203.0.113.9";
        for (int i = 0; i < 10; i++) {
            registerFrom(ip, registerRequest("throttle" + i, "限流测试", "WRONG-CODE"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_JOIN_CODE"));
        }

        registerFrom(ip, registerRequest("throttle10", "限流测试", "WRONG-CODE"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.details.retryAfterSeconds").isNumber());

        // A different client IP still has its own window.
        registerFrom("203.0.113.10", registerRequest("throttle11", "限流测试", "WRONG-CODE"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginAttemptsAreThrottledPerIpAndUsername() throws Exception {
        String ip = "203.0.113.11";
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/login")
                            .with(request -> {
                                request.setRemoteAddr(ip);
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", MEMBER_USERNAME, "password", "WrongPass123!"))))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login")
                        .with(request -> {
                            request.setRemoteAddr(ip);
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", MEMBER_USERNAME, "password", "WrongPass123!"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }
}