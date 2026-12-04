-- NetBoard schema, managed by Flyway. MySQL 8.4 LTS, utf8mb4.
-- board_state holds the single authoritative sequence used for WebSocket ordering/gap recovery.

CREATE TABLE board_state (
  id        BIGINT       NOT NULL,
  board_seq BIGINT       NOT NULL,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO board_state (id, board_seq) VALUES (1, 0);

CREATE TABLE tasks (
  id          CHAR(36)     NOT NULL,
  title       VARCHAR(240) NOT NULL,
  description TEXT         NULL,
  status      VARCHAR(12)  NOT NULL,
  priority    VARCHAR(12)  NOT NULL,
  assignee    VARCHAR(120) NULL,
  due_date    DATE         NULL,
  version     BIGINT       NOT NULL,
  created_at  DATETIME(6)  NOT NULL,
  updated_at  DATETIME(6)  NOT NULL,
  updated_by  VARCHAR(64)  NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_tasks_status (status),
  INDEX idx_tasks_updated_at (updated_at),
  INDEX idx_tasks_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Append-only operation audit. No token, join code or credential is ever stored here.
CREATE TABLE audit_log (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  event_type VARCHAR(24) NOT NULL,
  task_id    CHAR(36)    NOT NULL,
  actor      VARCHAR(64) NOT NULL,
  board_seq  BIGINT      NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_audit_created_at (created_at),
  INDEX idx_audit_task_id (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;