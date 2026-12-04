package com.example.netboard;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** A connection that never authenticates is closed with 4401 after the configured timeout. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "netboard.join-code=TEST-JOIN-CODE-2025",
        "netboard.admin-username=admin",
        "netboard.admin-password=AdminPass123!",
        "netboard.ws-auth-timeout-seconds=1"
})
class WebSocketAuthTimeoutTest {

    @LocalServerPort
    private int port;

    @Test
    void silentConnectionIsClosedWith4401() throws Exception {
        CloseListener listener = new CloseListener();
        WebSocket socket = HttpClient.newHttpClient()
                .newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), listener)
                .get(10, TimeUnit.SECONDS);

        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < deadline && listener.closeCode < 0) {
            Thread.sleep(50);
        }
        assertThat(listener.closeCode).isEqualTo(4401);
        try {
            socket.abort();
        } catch (Exception ignored) {
            // already closed by the server
        }
    }

    private static final class CloseListener implements WebSocket.Listener {

        private volatile int closeCode = -1;

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closeCode = statusCode;
            return null;
        }
    }
}