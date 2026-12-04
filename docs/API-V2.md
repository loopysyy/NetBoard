# NetBoard API v2 — 账号、角色与审核

本文件是 v2 前后端唯一契约。v1 的匿名 `join` 接口被账号体系取代。

## 0. 角色与权限矩阵

| 能力 | ADMIN | MEMBER |
|---|---|---|
| 登录 / 查看自己的资料 / 修改自己的资料与密码 | ✅ | ✅ |
| 查看看板与任务 | ✅ | ✅ |
| 新建任务、删除任务、改任意任务的全部字段 | ✅ | ❌ 403 |
| 认领未指派的 `TODO` 任务（自动指派给自己并进入 `DOING`） | ❌ 403 | ✅ |
| 推进自己任务的 `progress`（`status` 不能经 PATCH 修改，走流程接口） | ✅ | ✅（限本人任务） |
| 提交审核（`DOING` + `progress=100` → `REVIEW`） | ❌ 403 | ✅（限本人任务） |
| 审核（`REVIEW` → `DONE` 通过 / `DOING` 打回） | ✅ | ❌ 403 |
| 修改自己任务的标题/描述/优先级/指派人/截止日期/标签 | ✅ | ❌ 403 FIELD_FORBIDDEN |
| 评论：ADMIN 可评任意任务；MEMBER 仅可评指派给自己的任务 | ✅ | ✅（限本人任务） |
| 审核注册、启用/禁用成员、改角色、查看审计与系统设置 | ✅ | ❌ 403 |

- 角色：`ADMIN`、`MEMBER`；账号状态：`PENDING`、`ACTIVE`、`DISABLED`、`REJECTED`。
- 只有 `ACTIVE` 账号可登录；`PENDING` 登录返回 403 `ACCOUNT_PENDING`。
- 管理员账号由服务端通过环境变量 `NETBOARD_ADMIN_USERNAME` / `NETBOARD_ADMIN_PASSWORD` 在首次启动时创建（若库中无 ADMIN）。
- 注册必须同时提供加入码；注册成功后状态为 `PENDING`，需管理员审核通过才能登录。

## 1. 认证

### POST /api/auth/register（公开，按 IP 限流）
```json
{"username":"lisi","password":"Passw0rd!","nickname":"李四","joinCode":"...","email":"lisi@example.com","department":"研发部"}
```
- 201 `{"user": UserPublic}`（status=PENDING）
- 400 VALIDATION_ERROR；401 INVALID_JOIN_CODE；409 USERNAME_TAKEN；429 RATE_LIMITED
- 校验：username 4–20 `^[A-Za-z][A-Za-z0-9_.-]{3,19}$`；password 8–64；nickname 2–16 码点；department ≤40；email ≤120 且含 `@`（可空）。

### POST /api/auth/login（公开，按 IP+username 限流）
```json
{"username":"admin","password":"..."}
```
- 200 `{"token":"...","expiresInSeconds":7200,"user":UserPublic}`
- 401 INVALID_CREDENTIALS；403 ACCOUNT_PENDING / ACCOUNT_DISABLED（`details.status`）；429 RATE_LIMITED

### POST /api/auth/logout（Bearer）→ 204
### GET /api/auth/me（Bearer）→ UserPublic

### UserPublic
```json
{"id":"uuid","username":"lisi","nickname":"李四","email":"...","phone":"...","department":"研发部",
 "role":"MEMBER","status":"ACTIVE","bio":"...","createdAt":"ISO","lastLoginAt":"ISO|null","approvedAt":"ISO|null"}
```

### PATCH /api/profile（Bearer）
可提交 `nickname`、`email`、`phone`、`department`、`bio`（≤200）任意子集 → 200 UserPublic。
### POST /api/profile/password（Bearer）
`{"currentPassword":"...","newPassword":"..."}` → 204；当前密码错误 400。

## 2. 任务

### GET /api/tasks（Bearer）→ `{"tasks":[TaskResponse],"boardSeq":N}`
### GET /api/tasks/{id} → TaskResponse
### POST /api/tasks（ADMIN）
```json
{"title":"...","description":"...","status":"TODO","priority":"HIGH","assigneeUserId":"uuid|null",
 "dueDate":"2025-01-28","progress":0,"tags":["后端","接口"]}
```
201 + Location；MEMBER → 403；校验同 v1，另 progress 0–100、tags 最多 5 个且每个 1–16 码点。

### PATCH /api/tasks/{id}（Bearer）
`{"expectedVersion":3,"changes":{...}}`
- ADMIN 可改：title、description、status、priority、assigneeUserId、dueDate、progress、tags
- MEMBER：仅当任务 `assigneeUserId == 自己`，且 changes 只含 `progress`，否则 403 `FIELD_FORBIDDEN`（越权字段放 `details.fields`）。**成员不能通过 PATCH 改 `status`**，必须走下面的流转接口，防止绕过审核。
- 409 `VERSION_CONFLICT`（+details.currentTask）、404 TASK_NOT_FOUND 不变。

### 任务流转接口（具体按钮对应）

流程：`ADMIN 创建（TODO，可不指派）` → `MEMBER 认领` → `DOING` → `progress=100 后提交` → `REVIEW` → `ADMIN 通过` → `DONE`；`ADMIN 打回` → 回到 `DOING`。

#### POST /api/tasks/{id}/claim?expectedVersion=N（MEMBER）
认领：任务须为 `TODO` 且 `assigneeUserId` 为空；成功后 `assigneeUserId=自己`、`status=DOING`、`progress=0`，审计 `TASK_CLAIMED`。
- 非成员 → 403 `FORBIDDEN`；状态不符/已被认领 → 409 `TASK_STATE_INVALID`（`details.currentTask`）。

#### POST /api/tasks/{id}/submit?expectedVersion=N（负责人）
提交审核：任务须由本人负责、`status=DOING`、`progress=100`；成功后 `status=REVIEW`，审计 `TASK_SUBMITTED`。
- `progress<100` → 400 `VALIDATION_ERROR`（`details.fields.progress`）；状态不符 → 409 `TASK_STATE_INVALID`。

#### POST /api/tasks/{id}/review（ADMIN）
`{"expectedVersion":4,"approved":true,"comment":"可选意见"}`；任务须为 `REVIEW`。
- `approved=true` → `status=DONE`，审计 `TASK_APPROVED`；
- `approved=false` → `status=DOING`，审计 `TASK_REJECTED`；`comment` 非空时以管理员评论写入任务。
- 状态不符 → 409 `TASK_STATE_INVALID`。所有流转成功都会按 `boardSeq` 广播 `TASK_UPDATED`。

### DELETE /api/tasks/{id}?expectedVersion=N（ADMIN）→ 204

### TaskResponse
```json
{"id":"uuid","title":"...","description":"...","status":"TODO","priority":"HIGH",
 "assignee":"李四","assigneeUserId":"uuid|null","dueDate":"2025-01-28","progress":40,
 "tags":["后端"],"commentCount":2,"version":3,"createdAt":"ISO","updatedAt":"ISO","updatedBy":"张明"}
```

### GET /api/tasks/{id}/comments（Bearer）→ `{"items":[CommentItem]}`
### POST /api/tasks/{id}/comments（Bearer）`{"content":"..."}` → 201 CommentItem
- MEMBER 仅可评论指派给自己的任务，否则 403；content 1–500 码点；评论不推进 version/boardSeq。

### CommentItem
`{"id":"uuid","taskId":"uuid","userId":"uuid","author":"李四","content":"...","createdAt":"ISO"}`

## 3. 管理端（全部要求 ADMIN，否则 403 FORBIDDEN）

### GET /api/admin/overview
```json
{"usersTotal":6,"membersActive":5,"pendingUsers":1,"tasksTotal":12,
 "tasksByStatus":{"TODO":4,"DOING":3,"REVIEW":2,"DONE":3},"overdueTasks":1,
 "boardSeq":42,"onlineSessions":2,"recentAudit":[AuditItem]}
```

### GET /api/admin/users?status=&role=&q= → `{"items":[UserAdmin],"total":N}`
UserAdmin = UserPublic + `{"taskCount":3,"online":true}`

### POST /api/admin/users/{id}/approve → UserAdmin
### POST /api/admin/users/{id}/reject → UserAdmin（status=REJECTED）
### PATCH /api/admin/users/{id} `{"status":"ACTIVE|DISABLED","role":"ADMIN|MEMBER"}`
- 不能操作自己（409 SELF_ACTION_FORBIDDEN）；不能禁用/降级最后一个 ADMIN（409 LAST_ADMIN）。
### GET /api/admin/audit?limit=50 → `{"items":[AuditItem]}`
### AuditItem
`{"id":1,"type":"TASK_CREATED","taskId":"uuid","taskTitle":"...","actor":"张明","actorRole":"MEMBER","boardSeq":12,"createdAt":"ISO"}`
### GET /api/admin/settings → 只读配置
`{"boardName":"...","joinCodeMasked":"qpa_****vpAB","maxTasks":200,"maxSessions":20,"maxWs":20,"maxComments":500,"allowedOrigins":["..."],"serverPort":8081,"database":"MySQL 8.4","version":"1.0.0"}`

## 4. WebSocket（/ws）
- 首帧 `{"type":"AUTH","token":"..."}`，5s 内未认证关闭 4401；角色不再是 VIP。
- `AUTH_OK` payload：`{"nickname":"...","role":"ADMIN","boardSeq":N,"onlineCount":N}`
- 事件 `TASK_CREATED / TASK_UPDATED / TASK_DELETED / RESYNC_REQUIRED / PING / PONG / PRESENCE` 结构不变，任务 payload 为新 TaskResponse。
- `PRESENCE` 的 `members` 增加 `role` 字段。

## 5. 错误码补充
| code | HTTP | 场景 |
|---|---|---|
| FORBIDDEN | 403 | 角色/归属不允许 |
| FIELD_FORBIDDEN | 403 | 成员提交了越权字段（details.fields） |
| INVALID_CREDENTIALS | 401 | 用户名或密码错误 |
| INVALID_JOIN_CODE | 401 | 注册加入码错误 |
| ACCOUNT_PENDING | 403 | 账号待审核（details.status=PENDING） |
| ACCOUNT_DISABLED | 403 | 账号被禁用 |
| USERNAME_TAKEN | 409 | 用户名已存在 |
| SELF_ACTION_FORBIDDEN | 409 | 管理员对自身做禁用/降级 |
| LAST_ADMIN | 409 | 操作会导致没有管理员 |
| TASK_STATE_INVALID | 409 | 任务状态不允许该流转（如认领已指派任务、未完成就提交、非 REVIEW 任务审核），`details.currentTask` 返回最新任务 |

## 6. 数据库变更（V3）
- `users`：id CHAR(36) PK、username VARCHAR(32) UNIQUE、password_hash VARCHAR(100)、nickname VARCHAR(48)、email VARCHAR(120)、phone VARCHAR(32)、department VARCHAR(80)、role VARCHAR(12)、status VARCHAR(12)、bio VARCHAR(400)、created_at/updated_at DATETIME(6)、last_login_at DATETIME(6) NULL、approved_at DATETIME(6) NULL、approved_by VARCHAR(32)。
- `tasks` 增加：assignee_user_id CHAR(36) NULL、progress TINYINT NOT NULL DEFAULT 0、tags VARCHAR(255) NULL（JSON 数组文本）。
- `comments`：id CHAR(36) PK、task_id CHAR(36)、user_id CHAR(36)、author VARCHAR(48)、content VARCHAR(1000)、created_at DATETIME(6)，索引 task_id+created_at。
- `audit_log` 增加：task_title VARCHAR(240)、actor_role VARCHAR(12)。
- 现有 12 条演示任务的 assignee 文本保留；迁移时尽量按 nickname 关联 users（可空）。