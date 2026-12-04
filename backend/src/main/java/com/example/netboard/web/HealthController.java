package com.example.netboard.web;

import com.example.netboard.dto.HealthResponse;
import com.example.netboard.service.BoardSeqService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final DataSource dataSource;
    private final BoardSeqService boardSeqService;

    public HealthController(DataSource dataSource, BoardSeqService boardSeqService) {
        this.dataSource = dataSource;
        this.boardSeqService = boardSeqService;
    }

    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        boolean databaseUp;
        long boardSeq = 0;
        try (Connection connection = dataSource.getConnection()) {
            databaseUp = connection.isValid(2);
            if (databaseUp) {
                boardSeq = boardSeqService.currentSequence();
            }
        } catch (Exception e) {
            databaseUp = false;
        }
        if (!databaseUp) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new HealthResponse("DOWN", "DOWN", 0, Instant.now()));
        }
        return ResponseEntity.ok(new HealthResponse("UP", "UP", boardSeq, Instant.now()));
    }
}