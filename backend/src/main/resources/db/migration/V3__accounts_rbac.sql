-- V3: accounts with roles/approval, task assignment/progress/tags, comments and richer audit.
-- String UUID columns use VARCHAR(36) (not CHAR(36)) because Hibernate runs with
-- ddl-auto=validate and maps Java String to VARCHAR, exactly like V2 did for tasks.id.

CREATE TABLE users (
    id            VARCHAR(36)  NOT NULL,
    username      VARCHAR(32)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname      VARCHAR(48)  NOT NULL,
    email         VARCHAR(120) NULL,
    phone         VARCHAR(32)  NULL,
    department    VARCHAR(80)  NULL,
    role          VARCHAR(12)  NOT NULL,
    status        VARCHAR(12)  NOT NULL,
    bio           VARCHAR(400) NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    last_login_at DATETIME(6)  NULL,
    approved_at   DATETIME(6)  NULL,
    approved_by   VARCHAR(32)  NULL,
    PRIMARY KEY (id),
    -- utf8mb4_0900_ai_ci collation makes this unique index case-insensitive.
    UNIQUE KEY uq_users_username (username),
    KEY idx_users_status (status),
    KEY idx_users_role (role)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE comments (
    id         VARCHAR(36)   NOT NULL,
    task_id    VARCHAR(36)   NOT NULL,
    user_id    VARCHAR(36)   NOT NULL,
    author     VARCHAR(48)   NOT NULL,
    content    VARCHAR(1000) NOT NULL,
    created_at DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    KEY idx_comments_task_created (task_id, created_at),
    KEY idx_comments_user (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE tasks
    ADD COLUMN assignee_user_id VARCHAR(36) NULL AFTER assignee,
    ADD COLUMN progress TINYINT NOT NULL DEFAULT 0 AFTER due_date,
    ADD COLUMN tags VARCHAR(255) NULL AFTER progress,
    ADD KEY idx_tasks_assignee (assignee_user_id);

ALTER TABLE audit_log
    ADD COLUMN task_title VARCHAR(240) NULL AFTER task_id,
    ADD COLUMN actor_role VARCHAR(12) NULL AFTER actor;

-- Best-effort backfill for boards that already had textual assignees.
UPDATE tasks t
    JOIN users u ON u.nickname = t.assignee
SET t.assignee_user_id = u.id
WHERE t.assignee_user_id IS NULL;