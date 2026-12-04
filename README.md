# NetBoard — 局域网协作任务看板

Java 21 全栈课程设计：账号注册与管理员审核、角色权限（管理员 / 成员）、四列看板、乐观锁并发控制、WebSocket 实时同步、评论与个人资料、管理后台审计。

| 层 | 技术 |
|---|---|
| 后端 | JDK 21、Spring Boot 3.5.16、Spring Web、Spring WebSocket、Spring Data JPA、Flyway、MySQL 8.4 |
| 前端 | Vue 3、TypeScript、Vite 5、Pinia、Element Plus、hash 路由 |
| 测试 | JUnit 5 + MockMvc + JDK WebSocket、Vitest、Node 并发/广播检查脚本 |

## 功能

### 账号与权限
- **注册 / 登录**：注册需组织加入码，账号进入 `PENDING`，由管理员在后台审核通过后才能登录；密码 BCrypt 存储，登录发放 Bearer token（`sessionStorage`，关闭标签页失效）。
- **角色隔离**：`ADMIN` 管理全部任务、账号与配置；`MEMBER` 只能看到并推进**指派给自己**的任务（仅可修改状态与进度），不能建任务、删任务或改他人任务。
- **个人资料**：昵称、部门、邮箱、手机、简介；支持修改密码（8–64 位）。

### 看板
- **任务流转（按钮驱动）**：管理员创建任务进入「待处理」（可留空负责人）→ 成员点「认领任务」进入「进行中」→ 进度调到 100% 后点「提交管理员审核」进入「待审核」→ 管理员点「通过」放入「已完成」，或点「打回」并填写原因，任务回到「进行中」且原因写入评论。成员不能通过 PATCH 直接改状态，必须走流程接口。
- **四列视图**：待处理 / 进行中 / 待审核 / 已完成（`REVIEW` 为对照预期界面的扩展，见 `docs/ADR/0002-add-review-status.md`）。
- **任务模型**：标题、描述、负责人（`assigneeUserId`）、优先级、截止日期、标签（≤5 个）、进度 0–100%、评论数。
- **并发控制**：行级 `version` 乐观锁；冲突返回 409 与 `details.currentTask`，前端自动同步最新版本。
- **实时协作**：事件在事务提交后按 `boardSeq` 广播；序号缺口自动重拉快照；断线按 1/2/4/8/10 s 重连。
- **体验**：搜索、优先级/负责人筛选、统计条、拖拽换列、暗色主题、1280×800 及以下自适应。

### 管理后台
- **运营概览**：用户/待审核/任务/在线会话指标、状态分布、最近审计。
- **注册审核**：PENDING 列表一键通过/拒绝。
- **成员管理**：按状态/角色/关键词筛选，禁用/启用、调整角色；自身账号与最后一名管理员受保护。
- **任务总览**：全量任务表格，可新建、编辑、删除并指定负责人。
- **审计日志**：记录操作类型、任务标题、操作者、角色、`boardSeq` 与时间。
- **系统设置**：只读展示端口、数据库、限额、Origin 白名单等运行配置。

## 目录

```
backend/            Spring Boot 应用（Maven）
  src/main/java/com/example/netboard/
    config ws domain repository service web security validation exception dto
  src/main/resources/db/migration/   Flyway V1、V2、V3
  src/test/java/                     JUnit 5 + MockMvc + WebSocket 集成测试
frontend/           Vue 3 + Vite 应用
  src/views          登录/注册/看板/个人资料/管理后台
  src/components     看板列、任务卡、详情抽屉、任务弹窗、页头、头像
  src/stores         auth / board（含 boardSeq 应用算法）
  src/stores/board.spec.ts           Vitest：序号算法与任务派生状态
db/                 ER 图与建表参考（运行实际以 Flyway 为准）
docs/               SPEC、API-V2 契约、测试用例/报告、ADR、界面截图
scripts/            隔离环境与运行脚本（PowerShell / Node）
```

## 快速开始（隔离环境，不装系统级服务）

JDK、Maven、MySQL 全部放在项目目录或 ASCII 运行时目录，数据目录在 `.local/`，不注册 Windows 服务、不改系统 `PATH`。

```powershell
# 1. 配置环境变量（先复制模板，再填写自己的密码/加入码/管理员口令）
Copy-Item .env.example .env
notepad .env

# 2. 下载并解压 JDK 21 / Maven 3.9.9 / MySQL 8.4.0 到 .tools（已有工具链可跳过）
powershell -ExecutionPolicy Bypass -File scripts/setup-tools.ps1

# 3. 初始化并启动 MySQL（127.0.0.1:3307，数据在 .local/mysql-data）
powershell -ExecutionPolicy Bypass -File scripts/db-init.ps1
powershell -ExecutionPolicy Bypass -File scripts/db-start.ps1

# 4. 启动后端（默认 127.0.0.1:8081；首次启动用环境变量创建管理员）
powershell -ExecutionPolicy Bypass -File scripts/run-backend.ps1

# 5. 另开终端启动前端（默认 127.0.0.1:5174）
powershell -ExecutionPolicy Bypass -File scripts/frontend.ps1
```

浏览器打开 `http://127.0.0.1:5174/`。

### 一键启动 / 停止

日常演示不需要分别开三个终端，直接双击项目根目录的脚本即可：

| 操作 | 双击文件 | 等价命令 |
|---|---|---|
| 启动全部服务（MySQL + 后端 + 前端） | `启动NetBoard.cmd` | `powershell -ExecutionPolicy Bypass -File scripts/start-all.ps1` |
| 停止全部服务 | `停止NetBoard.cmd` | `powershell -ExecutionPolicy Bypass -File scripts/stop-all.ps1` |

`start-all.ps1` 会依次启动 MySQL、后端和前端，逐个等待健康检查通过，并打印入口地址；日志写入 `.local/logs/`，PID 写入 `.local/run/services.json`。`stop-all.ps1` 按 PID 关闭前端与后端，并通过 `mysqladmin` 优雅关闭 MySQL；只处理本项目启动的进程，不会误杀其它程序。

可选参数：`start-all.ps1 -Build`（先重新打包后端 jar）、`-NoFrontend`（只启动数据库与后端）；`stop-all.ps1 -KeepDatabase`（保留 MySQL）。

- 管理员：`.env` 中的 `NETBOARD_ADMIN_USERNAME` / `NETBOARD_ADMIN_PASSWORD`（首次启动自动创建）。
- 新成员：注册时填写 `NETBOARD_JOIN_CODE`，等待管理员在「注册审核」通过后登录。
- 演示数据：`powershell -ExecutionPolicy Bypass -File scripts/seed-demo.ps1 -Reset` 会创建 6 个演示成员（密码 `Member@2025`，可用 `NETBOARD_DEMO_PASSWORD` 覆盖）与 12 条任务。

### 常用脚本

| 脚本 | 作用 |
|---|---|
| `scripts/env.ps1` | 读取 `.env`、设置 `JAVA_HOME/MAVEN_HOME` 与项目内 Maven 仓库；路径含中文时自动把 MySQL 复制到 ASCII 运行时目录 |
| `scripts/db-init.ps1` | 初始化数据目录、创建 `netboard`/`netboard_test` 库与 `netboard_app` 账号 |
| `scripts/backend-test.ps1` | 在 `netboard_test` 上跑 `mvn test` |
| `scripts/run-backend.ps1` | 以隔离 TEMP 运行打包后的 `netboard.jar` |
| `scripts/seed-demo.ps1 -Reset` | 登录管理员 → 注册/审核演示成员 → 通过 API 写入 12 条任务 |
| `scripts/perf-check.mjs` | 10 会话 × 20 轮写操作并发检查，输出成功率与 p50/p95 |
| `scripts/ws-broadcast-check.mjs` | 两个独立 WebSocket 会话验证同一事件广播 |

## 测试结果

详见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)：

- 后端 `mvn test`：**61 个测试全部通过**（11 个测试类），覆盖注册/登录/审核、RBAC 字段级权限、任务流转（认领/提交/通过/打回）、评论、任务 CRUD、409 冲突、限流、WebSocket 鉴权/广播/序号连续。
- 前端 `npm test`：**7 个 Vitest 用例全部通过**（boardSeq 应用/忽略/gap、删除、PRESENCE 不计数、排序、我的任务过滤）。
- `npm run build` 与 `mvn -DskipTests package` 均成功。
- 性能：600 次写请求 100% 成功，p95 32 ms（本机单实例）。
- 界面截图：[管理员看板](docs/screenshots/v2-board-admin.png)、[成员看板](docs/screenshots/v2-board-member.png)、[任务详情](docs/screenshots/v2-task-drawer.png)、[登录](docs/screenshots/v2-login.png)、[注册](docs/screenshots/v2-register.png)、[运营概览](docs/screenshots/v2-admin-overview.png)、[注册审核](docs/screenshots/v2-admin-approvals.png)、[成员管理](docs/screenshots/v2-admin-users.png)、[任务总览](docs/screenshots/v2-admin-tasks.png)、[审计日志](docs/screenshots/v2-admin-audit.png)、[个人资料](docs/screenshots/v2-profile.png)、[暗色主题](docs/screenshots/v2-board-dark.png)。
- 任务流转截图：[成员认领与提交](docs/screenshots/v3-member-submitted.png)、[管理员审核按钮](docs/screenshots/v3-board-admin.png)、[审核结果](docs/screenshots/v3-board-admin-reviewed.png)、[打回意见](docs/screenshots/v3-member-rejected.png)。

## 配置项

| 变量 | 说明 |
|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | MySQL 连接；口令只放 `.env`，代码无默认值 |
| `NETBOARD_JOIN_CODE` | 注册加入码，必填，常量时间比较 |
| `NETBOARD_ADMIN_USERNAME` / `NETBOARD_ADMIN_PASSWORD` | 首次启动时创建的管理员账号（无 ACTIVE 管理员时生效） |
| `NETBOARD_ALLOWED_ORIGINS` | HTTP CORS 与 WebSocket Origin 白名单，逗号分隔 |
| `SERVER_PORT` / `SERVER_ADDRESS` | 后端监听，默认 `8081` / `127.0.0.1` |
| `NETBOARD_DEV_PORT` / `NETBOARD_BACKEND_URL` | Vite 开发端口与 `/api`、`/ws` 代理目标 |

安全基线：加入码、数据库口令、管理员口令只来自环境变量；密码 BCrypt 存储、token 仅存 SHA-256 摘要；WebSocket 首帧必须 5 秒内 `AUTH`；未知路径不回显内部异常；前端不使用 `v-html`。

## 设计文档

- [docs/SPEC.md](docs/SPEC.md)：原始需求、API、事件协议与验收标准
- [docs/API-V2.md](docs/API-V2.md)：账号/权限/审核/评论/管理端接口契约
- [docs/TEST_CASES.md](docs/TEST_CASES.md)：TC-01～TC-24
- [docs/TEST_REPORT.md](docs/TEST_REPORT.md)：实测命令、结果、缺陷复测
- [docs/ADR/0001-adopt-java21-web-stack.md](docs/ADR/0001-adopt-java21-web-stack.md)：技术栈基线
- [docs/ADR/0002-add-review-status.md](docs/ADR/0002-add-review-status.md)：四列看板与 `REVIEW` 状态扩展
- [docs/ADR/0003-rbac-and-approval.md](docs/ADR/0003-rbac-and-approval.md)：角色权限、注册审核与管理后台
- [docs/ADR/0004-task-workflow.md](docs/ADR/0004-task-workflow.md)：认领—提交审核—通过/打回的任务流转设计