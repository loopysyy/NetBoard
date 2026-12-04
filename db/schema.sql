-- NetBoard 数据库结构参考（MySQL 8.4）
-- 运行时的权威迁移脚本是 backend/src/main/resources/db/migration/V1__init.sql 与 V2__uuid_columns.sql，
-- 本文件把两者合并成一份便于 ER 审阅/课程报告引用的完整结构。

CREATE DATABASE IF NOT EXISTS netboard
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE netboard;

-- 单看板：只有一行 id=1，board_seq 是全局事件序号（每次写事务 +1）
CREATE TABLE IF NOT EXISTS board_state (
  id        BIGINT NOT NULL PRIMARY KEY,
  board_seq BIGINT NOT NULL DEFAULT 0
) ENGINE = InnoDB;

INSERT INTO board_state (id, board_seq)
VALUES (1, 0)
ON DUPLICATE KEY UPDATE id = id;

-- 任务：version 由条件 UPDATE 维护，创建时为 1
CREATE TABLE IF NOT EXISTS tasks (
  id          VARCHAR(36)  NOT NULL PRIMARY KEY,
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
  KEY idx_tasks_status (status),
  KEY idx_tasks_updated_at (updated_at),
  KEY idx_tasks_created_at (created_at)
) ENGINE = InnoDB;

-- 活动时间线：与任务写操作在同一事务内插入
CREATE TABLE IF NOT EXISTS audit_log (
  id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  event_type VARCHAR(24) NOT NULL,
  task_id    VARCHAR(36) NULL,
  actor      VARCHAR(64) NOT NULL,
  board_seq  BIGINT      NOT NULL,
  created_at DATETIME(6) NOT NULL,
  KEY idx_audit_created_at (created_at),
  KEY idx_audit_task_id (task_id)
) ENGINE = InnoDB;