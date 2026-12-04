# 数据库设计

数据库：MySQL 8.4 LTS，字符集 `utf8mb4` / `utf8mb4_0900_ai_ci`，存储引擎 InnoDB。
运行时结构由 Flyway 管理：

- `backend/src/main/resources/db/migration/V1__init.sql`：建表 + 单看板行 `board_state(1, 0)`
- `backend/src/main/resources/db/migration/V2__uuid_columns.sql`：`CHAR(36)` → `VARCHAR(36)`，满足 Hibernate 校验

`schema.sql` 是合并后的可读版本，仅用于 ER 审阅与课程报告，应用启动不会执行它。

## ER 关系

```mermaid
erDiagram
    BOARD_STATE ||--o{ TASKS : "board_seq 排序"
    TASKS ||--o{ AUDIT_LOG : "task_id（删除任务后保留审计）"

    BOARD_STATE {
        bigint id PK "固定 1"
        bigint board_seq "全局事件序号"
    }
    TASKS {
        varchar id PK "服务端 UUID"
        varchar title "1-60 码点"
        text description "0-500 码点"
        varchar status "TODO/DOING/REVIEW/DONE"
        varchar priority "LOW/MEDIUM/HIGH"
        varchar assignee "0-30 码点"
        date due_date "可空"
        bigint version "从 1 开始，乐观锁"
        datetime created_at
        datetime updated_at
        varchar updated_by "昵称"
    }
    AUDIT_LOG {
        bigint id PK "自增"
        varchar event_type "TASK_CREATED/UPDATED/DELETED"
        varchar task_id "可空，不设外键以保留历史"
        varchar actor "昵称"
        bigint board_seq "与事件同序号"
        datetime created_at
    }
```

## 关键约束

1. **单看板**：`board_state` 只有 `id=1` 一行；每次写事务先 `SELECT ... FOR UPDATE` 锁该行并自增 `board_seq`，因此序号顺序 = 事务提交顺序，前端可安全地用 `boardSeq` 检测缺口。
2. **乐观锁**：任务的 `version` 不交给 JPA `@Version`，而是由
   `UPDATE tasks SET version = version + 1 ... WHERE id = ? AND version = ?` 条件更新维护；
   影响行数为 0 时区分 404 与 409，并把当前任务放进 `details.currentTask` 返回。
3. **审计**：`audit_log.task_id` 不加外键，任务删除后仍保留“谁在什么序号删除了哪条任务”的历史。
4. **容量**：单看板最多 200 个任务（服务端强制），最多 20 个在线会话。
5. **时区**：JDBC 连接使用 UTC，接口以 ISO-8601（`Instant`/`DATE`）输出，前端按本地时区展示。

## 索引说明

| 表 | 索引 | 用途 |
|---|---|---|
| `tasks` | `PRIMARY KEY(id)` | 按 ID 读取/条件更新 |
| `tasks` | `idx_tasks_status` | 看板四列分组 |
| `tasks` | `idx_tasks_updated_at` | 列内排序、最近更新 |
| `tasks` | `idx_tasks_created_at` | 活动/排序兜底 |
| `audit_log` | `idx_audit_created_at` | 最近活动时间线（取前 50 条） |
| `audit_log` | `idx_audit_task_id` | 单任务历史追踪 |