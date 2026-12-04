# NetBoard：基于 Java 21 + Spring Boot + Vue 3 的局域网实时协作任务看板

> **课程**：《Java语言及网络编程》2026—2027 学年课程项目  
> **项目形态**：前后端分离 Web 应用，单机或局域网部署  
> **技术基线**：JDK **21** + Spring Boot **3.5.x** + Vue **3** + WebSocket + MySQL **8.4 LTS**  

---

## 0. 项目摘要

**项目定位：** 开发一套适合课程小组使用的多人任务协作系统。用户通过浏览器加入同一看板，创建、编辑、移动和删除任务；多个浏览器实时接收任务变更。两个人同时编辑同一任务时，服务端通过版本号拒绝后提交者的旧数据；刷新和服务器重启不会丢失已提交的数据。

**为什么仍然适合 Java 网络编程课程？**

- Spring Boot 后端全部使用 **Java 21** 编写，包括 HTTP REST API、WebSocket 长连接、会话管理、事务与并发控制。
- 需要解释 **HTTP 请求/响应** 与 **WebSocket 全双工长连接** 的区别，以及服务端如何向多个浏览器推送事件。
- 需要设计协议格式、连接鉴权、广播顺序、断线恢复、冲突检测和错误反馈；不是只有普通 CRUD。

### 0.1 成功的课堂演示（约 5 分钟）

<!-- 1. 启动 MySQL 和 Spring Boot，打开两个浏览器窗口（A 与 B）。
2. A 创建“完成课程报告”，B 无需刷新就看到新任务。
3. A 把任务从“待处理”移动到“进行中”，B 同步更新。
4. A、B 基于同一版本打开编辑框；A 先保存成功，B 再保存收到 **HTTP 409 / VERSION_CONFLICT**，界面提供“加载最新版本”，不静默覆盖。
5. B 断开网络或关闭浏览器，再打开后重新获取完整任务列表，显示最新结果。
6. 重启后端，任务依然保存在 MySQL；最后展示自动化测试报告和真实的性能数据。 -->

### 0.2 最终交付清单

| 交付物 | 具体内容 | 必需 |
|---|---|---|
| `backend/` | 可运行的 Spring Boot Java 21 后端 | 是 |
| `frontend/` | Vue 3 + TypeScript 前端页面 | 是 |
| `db/` | 初始化 SQL / Flyway 数据库迁移脚本 | 是 |
| `docs/SPEC.md` | 本需求、设计、接口、验收规格 | 是 |
| `docs/TEST_CASES.md` | 测试用例及 FR/NFR 映射 | 是 |
| `docs/TEST_REPORT.md` | 真实测试命令、输出、截图 | 是 |
| `README.md`、课程报告、汇报 PPT | 部署步骤、设计与验收证据 | 是 |

---

## 1. 需求分析与范围

### 1.1 使用场景与角色

**目标场景**：一个 2～10 人课程小组，在同一台电脑或同一局域网使用任务看板，共同跟踪任务完成情况。浏览器通过后端地址访问服务，后端连接一台 MySQL 数据库。

**角色**：普通参与者（通过昵称和看板加入码加入）与本地服务管理员（启动、配置、停止服务和备份数据库）。MVP 不做复杂 RBAC/多角色体系。

**核心实体**：任务、加入会话、看板序号。任务字段：唯一 ID、标题、描述、状态、优先级、指派人、截止日期、版本号、创建和修改时间、修改人。

### 1.2 MVP 必需功能

| ID | 功能需求 | 可观察验收条件 | 等级 |
|---|---|---|---|
| FR-01 | 系统启动 | `GET /api/health` 返回健康状态；MySQL 连接正常；未初始化时可完成数据库建表 | P0 |
| FR-02 | 加入看板 | 用户输入合法昵称和加入码，获得服务端签发的短期会话 token；错误码不能加入 | P0 |
| FR-03 | 获取任务列表 | `GET /api/tasks` 返回最新任务和 `boardSeq`，浏览器正确渲染三列 | P0 |
| FR-04 | 创建任务 | 服务端校验字段，生成 UUID 和 `version=1`，保存成功后返回 201 | P0 |
| FR-05 | 编辑任务 | 修改标题、描述、优先级、指派人、截止日期；成功时版本 +1 | P0 |
| FR-06 | 移动任务 | 状态仅允许 `TODO / DOING / DONE`，状态变更版本 +1 | P0 |
| FR-07 | 删除任务 | 删除时须提供 `expectedVersion`，成功返回 204 并通知其他浏览器 | P0 |
| FR-08 | 实时广播 | A 的成功变更能通过 WebSocket 通知已连接的 B；B 无需手动刷新即可更新 | P0 |
| FR-09 | 并发冲突 | 两个用户提交同一旧版本，仅一个修改成功，另一个获 409 和最新任务 | P0 |
| FR-10 | 断线重连 | WebSocket 断线显示离线，恢复连接后获取最新完整快照 | P0 |
| FR-11 | 持久化恢复 | MySQL 中已提交的任务在后端重启后恢复，版本号不重置 | P0 |
| FR-12 | 错误提示 | 字段错误 400、未授权 401、任务不存在 404、版本冲突 409 清晰反馈 | P0 |
| FR-13 | 任务检索 | 按标题关键词和状态筛选，不影响其他用户数据 | P1 |
| FR-14 | 在线人数 | 展示最近连接的在线会话数量，断开及时更新 | P1 |
| FR-15 | 操作审计 | 记录变更类型、任务 ID、操作者和时间，不记敏感 token | P1 |

**字段校验**：

- `title`：去除首尾空格后 1～60 个 Unicode 码点；`description`：0～500 个 Unicode 码点。
- `assignee`：0～30 个 Unicode 码点；`nickname`：2～16 个 Unicode 码点。
- `status`：`TODO`、`DOING`、`DONE`；`priority`：`LOW`、`MEDIUM`、`HIGH`。
- `dueDate`：可为空；非空为 ISO 日期 `YYYY-MM-DD`；以应用约定时区显示，不在服务器自行猜测时区。
- `taskId` 服务端生成 UUID，`version` 初值为 1；请求不可指定 `createdAt`、`updatedAt`、`updatedBy` 或后端版本。
- 看板最大 200 个任务；MVP 允许最多 20 个在线会话，超过时返回明确错误。

### 1.3 非功能需求

| ID | 约束/指标 | 验证 |
|---|---|---|
| NFR-01 | 后端用 **JDK 21** 编译和运行；`mvn -version` 必须显示 Java 21 | 环境记录与构建日志 |
| NFR-02 | 使用 Spring Boot 3.5.x、Vue 3、MySQL 8.4 LTS，版本由 lockfile/pom 固定 | 依赖审计 |
| NFR-03 | REST API 出错返回稳定的 HTTP 状态码和应用错误码 | API 集成测试 |
| NFR-04 | 两个浏览器实时同步：在本地稳定环境，成功操作后其他在线客户端 2 秒内收到并显示变更 | 浏览器双端计时录像或 E2E |
| NFR-05 | 10 个客户端各提交 20 次互不冲突的操作，成功率 ≥99%，p95 响应 ≤1000 ms（本机环境） | 压测脚本和采样报告 |
| NFR-06 | 会话无效、畸形 JSON、超大消息不会导致后端整体退出 | 边界测试 |
| NFR-07 | 所有写操作在事务提交完成后返回成功；重启后不丢已确认提交 | 事务/重启测试 |
| NFR-08 | 仅在 localhost 默认运行；如开放局域网地址须配置来源限制 | 配置检查 |
| NFR-09 | `.env`、口令、token、数据库凭证不提交 Git；日志不打印敏感信息 | 安全审查 |
| NFR-10 | Vue 页面支持 Chrome/Edge 现代版本；窄屏内容可滚动，不遮挡主要按钮 | 目视和浏览器 E2E |

> 性能测试报告需写明机器配置、浏览器、JDK、数据库版本、任务数量、网络环境与统计方法。

### 1.4 明确不做

注册找回密码、跨组织多租户、复杂权限控制、文件上传、聊天、支付、移动 APP、Redis/Kafka、微服务集群、公网正式商用部署。可在 MVP 完成后加分，不得抢占核心网络同步开发时间。

---

## 2. 技术选型、环境与版本

| 层 | 技术 | 用途和选择理由 |
|---|---|---|
| Java 后端语言 | **JDK 21 LTS** | 新版语言/运行时；统一基线，避免 Java 17/21 混用 |
| 后端框架 | **Spring Boot 3.5.x** | REST、依赖注入、Bean Validation、事务、WebSocket 支持完善 |
| 网络服务 | Spring MVC + Spring WebSocket | HTTP CRUD + 服务端实时事件推送；底层基于 TCP |
| ORM | Spring Data JPA + Hibernate | 数据库事务、乐观锁字段 `@Version`、实体持久化 |
| 数据库 | **MySQL 8.4 LTS** | 任务长期存储、唯一键和事务隔离 |
| 数据库版本迁移 | Flyway | 保证数据库结构可重复初始化 |
| 前端框架 | **Vue 3 + TypeScript** | 响应式任务状态、类型化 API/事件 |
| 前端工程化 | Vite + npm | 热更新、打包与构建 |
| UI | Element Plus + CSS | 表单、弹窗、任务卡片、状态提示；减少低价值重复编码 |
| 前端状态 | Pinia | 存储任务列表、会话和网络状态 |
| API 请求 | Axios | REST 调用、统一错误处理与 token 附带 |
| 后端构建 | Maven 3.9.x | 固定依赖、测试和打包 |
| 前端运行时 | Node.js 24 LTS | Vite 和现代前端工具链 |
| 后端测试 | JUnit 5 + Spring Boot Test + MockMvc + Testcontainers（推荐） | 单元/HTTP/数据库集成测试 |
| 前端测试 | Vitest + Vue Test Utils + Playwright | 组件测试与两页面端到端验收 |
| 版本控制 | Git + Gitee/GitHub | 保留需求变更、代码和实验依据 |

**说明**：Spring Boot 3.5.x 对 Java 21 兼容；此处选 3.5.x 是为了课程项目减少不必要的主版本升级工作。实际生成工程时固定当时可用的 3.5.x 修订版本并提交 Maven Wrapper，禁止随手换框架主版本。

### 2.1 开发环境核验

建议 Windows 11 或 Linux；IDEA 社区版/Ultimate、VS Code 均可。**不要同时把 Java 17 和 Java 21 当作该项目的编译环境。**

```powershell
java -version
javac -version
mvn -version
node -v
npm -v
mysql --version
```

期望 `java` 和 `javac` 为 `21.x`；Maven 使用 JDK 21；Node 采用 24 LTS；MySQL 为 8.4 系列。

`backend/pom.xml` 应明确：

```xml
<properties>
    <java.version>21</java.version>
    <maven.compiler.release>21</maven.compiler.release>
</properties>
```

**注意**：只修改 `pom.xml` 并不能保证本机使用 Java 21，还需确认 `JAVA_HOME`、IDE 的 Project SDK、Maven Runner JDK 与部署 JDK 均指向 21。禁止在 Java 17 环境下混用 21 字节码。

---

## 3. 总体架构与网络链路

```mermaid
flowchart LR
  A[浏览器 A / Vue 3] -->|HTTP REST| S[Spring Boot / Java 21]
  B[浏览器 B / Vue 3] -->|HTTP REST| S
  A <-->|WebSocket /ws| S
  B <-->|WebSocket /ws| S
  S --> C[Controller / Validation]
  C --> D[TaskService / Transaction]
  D --> E[(MySQL 8.4)]
  D --> F[Commit 后的事件发布器]
  F --> A
  F --> B
```

**职责分工**：

- **HTTP REST**：用于加入看板、读取完整快照、创建/编辑/移动/删除任务。请求可携带 expectedVersion；响应返回确定的成功/失败状态。
- **WebSocket**：用于服务端主动推送 `TASK_CREATED`、`TASK_UPDATED`、`TASK_DELETED`、`RESYNC_REQUIRED` 等事件；MVP 不允许客户端通过 WS 直接改数据库。
- **MySQL**：权威数据源；任何成功写入必须在数据库事务提交后才向客户端确认成功。
- **Vue/Pinia**：本地视图副本；收到事件后更新页面；检测到序号缺口则重新 GET 全量快照。

### 3.1 完整写入路径

1. Vue 发送 `PATCH /api/tasks/{id}`，携带 `expectedVersion`。
2. 后端验证会话、字段及任务是否存在，开始事务。
3. 检查任务当前版本，执行更新，使版本 `+1`。
4. 同事务推进 `board_state.board_seq`，**成功事务仅递增一次**。
5. MySQL 提交完成；服务端返回更新任务和 `boardSeq`。
6. 事务提交后，通过 WebSocket 发送事件，其他浏览器更新视图；如果发送失败，客户端在重连/重新同步时恢复。

### 3.2 WebSocket 与 TCP 的课程说明

WebSocket 首先通过 HTTP Upgrade 完成协议升级，之后在同一 TCP 连接上交换 WebSocket 帧；与传统 HTTP 的主要不同在于服务器能够主动推送。无需自己编写 Socket 分帧，但必须理解连接生命周期、心跳、并发广播、异常断开、消息顺序和客户端重连。

### 3.3 建议目录

```text
netboard/
├─ backend/
│  ├─ pom.xml
│  ├─ .mvn/                    # 若采用 Maven Wrapper
│  └─ src/
│     ├─ main/
│     │  ├─ java/com/example/netboard/
│     │  │  ├─ NetBoardApplication.java
│     │  │  ├─ config/        # CORS、WebSocket、配置
│     │  │  ├─ controller/    # REST API
│     │  │  ├─ dto/           # 请求/响应/错误格式
│     │  │  ├─ entity/        # Task、BoardState
│     │  │  ├─ repository/    # JPA
│     │  │  ├─ service/       # 会话、任务、事务与版本控制
│     │  │  ├─ websocket/     # 鉴权、连接、事件广播
│     │  │  └─ exception/     # 全局异常映射
│     │  └─ resources/
│     │     ├─ application.yml
│     │     └─ db/migration/V1__init.sql
│     └─ test/java/com/example/netboard/
├─ frontend/
│  ├─ package.json
│  ├─ package-lock.json
│  ├─ vite.config.ts
│  └─ src/
│     ├─ api/                # Axios 封装
│     ├─ components/         # TaskCard/TaskDialog/KanbanColumn
│     ├─ views/              # JoinView/BoardView
│     ├─ stores/             # Pinia
│     ├─ services/           # WebSocket 重连/同步
│     ├─ types/              # API/WS TypeScript 类型
│     └─ tests/
├─ docs/
│  ├─ SPEC.md
│  ├─ TEST_CASES.md
│  ├─ TEST_REPORT.md
│  └─ ADR/                 # 重要方案选择记录
├─ .env.example
├─ .gitignore
└─ README.md
```

---

## 4. 数据库设计

### 4.1 逻辑结构

`tasks` 表：

| 字段 | SQL 类型 | 约束 | 意义 |
|---|---|---|---|
| `id` | `CHAR(36)` | PK | UUID |
| `title` | `VARCHAR(240)` | NOT NULL | Unicode 码点数由 Java 校验 |
| `description` | `TEXT` | NULL | 说明 |
| `status` | `VARCHAR(12)` | NOT NULL | TODO / DOING / DONE |
| `priority` | `VARCHAR(12)` | NOT NULL | LOW / MEDIUM / HIGH |
| `assignee` | `VARCHAR(120)` | NULL | 指派人昵称 |
| `due_date` | `DATE` | NULL | 截止日期 |
| `version` | `BIGINT` | NOT NULL | 乐观版本号 |
| `created_at` | `DATETIME(6)` | NOT NULL | UTC 创建时间 |
| `updated_at` | `DATETIME(6)` | NOT NULL | UTC 最后修改时间 |
| `updated_by` | `VARCHAR(64)` | NOT NULL | 修改会话显示名/标识 |

`board_state`：固定一行 `id=1`，`board_seq BIGINT NOT NULL`，表示成功写操作提交后累计序号；数据库行锁维护它的原子性。

### 4.2 初始迁移脚本（设计示例）

```sql
CREATE TABLE board_state (
  id BIGINT PRIMARY KEY,
  board_seq BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO board_state(id, board_seq) VALUES (1, 0);

CREATE TABLE tasks (
  id CHAR(36) PRIMARY KEY,
  title VARCHAR(240) NOT NULL,
  description TEXT NULL,
  status VARCHAR(12) NOT NULL,
  priority VARCHAR(12) NOT NULL,
  assignee VARCHAR(120) NULL,
  due_date DATE NULL,
  version BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  updated_by VARCHAR(64) NOT NULL,
  INDEX idx_tasks_status(status),
  INDEX idx_tasks_updated_at(updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

**与 JPA 的关系**：推荐 `@Version` 管理 `Task.version`，新增任务版本值和更新策略要用集成测试验证，不依赖想当然的初始值；数据库建表以 Flyway 为准，生产/演示环境禁止通过 `ddl-auto=create` 悄悄清空数据。

### 4.3 一致性规则

- 更新/删除必须携带 `expectedVersion`，服务端不得忽略。
- 在数据库事务中使用 `@Version` 或有版本条件的 SQL 检测冲突；冲突返回 `409`。
- 同一事务中推进 `board_seq`；失败回滚，不递增序号。
- 并发更新任务时，仅一次可基于旧版本成功；其余失败。
- `@Transactional` 方法内部不直接给浏览器发送“已成功”的事件；事件在事务提交后派发。
- MVP 以**单个 Spring Boot 实例**为前提，多实例扩展需要额外的跨实例消息总线，不包含在本课程范围。

---

## 5. HTTP REST 协议设计

### 5.1 基本约定

- API 前缀：`/api`，后端开发端口：`8080`；前端开发端口：`5173`；WebSocket 端点：`/ws`。
- 使用 JSON UTF-8；`Content-Type: application/json`；日期 ISO 8601。
- 错误结构固定：`{ "code": "VERSION_CONFLICT", "message": "任务已被其他用户更新", "details": {...} }`。
- 默认只信任本机 Vite Origin；局域网部署时显式配置可信 Origin 白名单，不能直接设 `*`。

### 5.2 API 列表

| 方法与路径 | 目的 | 成功 | 失败重点 |
|---|---|---|---|
| `POST /api/session/join` | 提交昵称和加入码，获得短期 token | 200 | 400 / 401 / 429 |
| `GET /api/health` | 健康检查 | 200 | 503 |
| `GET /api/tasks` | 获取完整快照（任务 + `boardSeq`） | 200 | 401 |
| `GET /api/tasks/{id}` | 获取单项详情 | 200 | 401 / 404 |
| `POST /api/tasks` | 创建任务 | 201 | 400 / 401 / 409 |
| `PATCH /api/tasks/{id}` | 更新字段、移动状态 | 200 | 400 / 401 / 404 / 409 |
| `DELETE /api/tasks/{id}?expectedVersion=3` | 按版本删除 | 204 | 401 / 404 / 409 |

**鉴权最简方案（可信局域网演示）**：`/api/session/join` 在校验加入码后生成不可预测的短期 token；REST 请求使用 `Authorization: Bearer <token>`；浏览器 `sessionStorage` 暂存 token（刷新浏览器可继续使用，关闭标签会清除），服务端内存保持会话过期时间。WebSocket 建立后，首条消息发 `AUTH` 携带 token，必须在 5 秒内验证，否则关闭；在验证成功前不订阅、不返回任务数据。浏览器原生 WebSocket 无法自定义 Authorization 头，因此采用连接后首条 `AUTH` 消息携带 token 的方式。

此方案适用于本机或可信局域网演示；跨网络部署需改用 HTTPS/WSS、正规认证及安全加固。

### 5.3 请求与响应示例

**加入看板**：

```http
POST /api/session/join
Content-Type: application/json

{"nickname":"小李","joinCode":"<演示时填写>"}
```

```json
{"token":"<服务器生成的随机 token>","expiresInSeconds":7200,"nickname":"小李"}
```

**创建任务**：

```http
POST /api/tasks
Authorization: Bearer <token>
Content-Type: application/json

{"title":"完成课程展示","description":"整理演示视频和测试证据","status":"TODO","priority":"HIGH","assignee":"小李","dueDate":"2026-12-15"}
```

```json
{"task":{"id":"4eb89c39-bb14-4228-9770-6122831f5791","title":"完成课程展示","status":"TODO","priority":"HIGH","version":1},"boardSeq":6}
```

**更新任务**：

```http
PATCH /api/tasks/4eb89c39-bb14-4228-9770-6122831f5791
Authorization: Bearer <token>
Content-Type: application/json

{"expectedVersion":1,"changes":{"status":"DOING"}}
```

成功返回 `{ "task": { ... "version": 2 }, "boardSeq": 7 }`；冲突返回：

```json
{"code":"VERSION_CONFLICT","message":"该任务已被其他用户修改，请先查看最新版本","details":{"currentTask":{"id":"4eb89c39-bb14-4228-9770-6122831f5791","version":2,"status":"DOING"}}}
```

### 5.4 错误码与 HTTP 状态码

| HTTP | 应用错误码 | 处理 |
|---|---|---|
| 400 | `VALIDATION_ERROR` | 高亮具体非法字段 |
| 401 | `UNAUTHORIZED` | 返回加入页面 |
| 404 | `TASK_NOT_FOUND` | 关闭失效的编辑弹窗并刷新 |
| 409 | `VERSION_CONFLICT` | 展示最新版本，引导用户重新编辑 |
| 409 | `TASK_LIMIT_REACHED` | 告知任务数量上限 |
| 429 | `RATE_LIMITED` | 提醒稍后再试 |
| 500 | `INTERNAL_ERROR` | 展示通用错误，不泄露数据库详情 |
| 503 | `SERVICE_UNAVAILABLE` | 显示后端或数据库未就绪 |

---

## 6. WebSocket 事件协议和断线恢复

### 6.1 连接建立与鉴权

1. 浏览器连接 `ws://localhost:8080/ws`（正式 HTTPS 对应 `wss://`）。
2. 浏览器在 WebSocket `onopen` 后发 `{ "type": "AUTH", "token": "..." }`。
3. 服务端验证 token；成功返回 `AUTH_OK` 和当前 `boardSeq`；失败返回错误后关闭连接。
4. 客户端调用 `GET /api/tasks` 获取完整快照，再进入事件接收态。
5. WS 消息到达和快照获取存在竞态：客户端应先缓存事件，快照完成后按 `boardSeq` 顺序处理；缺口或无法确认一致性时重新获取快照。

### 6.2 服务器事件格式

```json
{
  "type": "TASK_UPDATED",
  "boardSeq": 7,
  "eventId": "f8379b60-7b85-4cac-b98f-e4b5dfe1b8bf",
  "sentAt": "2026-11-21T11:00:00Z",
  "payload": {
    "task": {
      "id": "4eb89c39-bb14-4228-9770-6122831f5791",
      "status": "DOING",
      "version": 2
    }
  }
}
```

事件类型：`TASK_CREATED`、`TASK_UPDATED`、`TASK_DELETED`、`RESYNC_REQUIRED`、`PING`/`PONG`。删除事件包含 `taskId` 与事务后的 `boardSeq`。**同一任务变更不应由前端猜测修改成功，HTTP 响应是写操作成功的权威确认。**

### 6.3 序号恢复算法

- `incoming.boardSeq <= local.boardSeq`：已处理/过期事件，忽略。
- `incoming.boardSeq == local.boardSeq + 1`：应用事件，序号加 1。
- `incoming.boardSeq > local.boardSeq + 1`：出现缺口，调用 `GET /api/tasks` 获取全量快照，并替换本地状态。
- WebSocket `onclose`：显示离线和重连状态；采用有限次数指数退避重连，例如 1s、2s、4s、8s、最大 10s；重连成功后全量同步。
- 快照响应与并发 WS 事件必须防竞态：缓冲事件后按序应用；不允许旧快照覆盖更新的状态。

**消息可靠性边界**：单实例、无消息队列的 MVP 中，若服务器在提交事务与广播之间崩溃，事件可能无法送达；客户端通过重新获取 MySQL 快照恢复到最终状态。实时推送不等同于持久消息队列。

### 6.4 网络测试重点

- 两个浏览器处于不同 WebSocket 连接；事件广播不能只推送当前发起者。
- 无认证连接不得接收看板数据。
- 同一个浏览器多标签和主动断开时，服务端必须清理连接并控制资源占用。
- 大消息、格式错误、频繁重连、连接上限和异常关闭都不能导致服务端整体崩溃。
- 前端连接状态明确显示在线/断线/重连中；错误不会无限弹窗。

---

## 7. 前端 UI / UX 设计

### 7.1 界面结构

```text
┌────────────────────────────────────────────────────────────────────┐
│ NetBoard   新建任务    搜索任务                   用户/连接状态     │
├────────────┬─────────────────────────────────┬────────────────────┤
│ 全部任务    │ 待处理      进行中       已完成     │ 任务详情          │
│ 我的任务    │ ┌────────┐ ┌────────┐ ┌────────┐ │ 标题 [          ] │
│ 今日截止    │ │任务卡片│ │任务卡片│ │任务卡片│ │ 描述 [          ] │
│ 已完成      │ └────────┘ └────────┘ └────────┘ │ 状态/优先级/指派   │
│             │                                 │ 保存/删除          │
├────────────┴─────────────────────────────────┴────────────────────┤
│ 已连接 WebSocket · 实时同步正常 · 当前 boardSeq: 123               │
└────────────────────────────────────────────────────────────────────┘
```

**页面**：

1. `JoinView.vue`：服务端地址（开发期固定为同源 API）、昵称、加入码、加入按钮、错误提示。
2. `BoardView.vue`：三列 Kanban 看板；新建任务、选中编辑、删除确认；搜索与筛选可放在第二阶段。
3. 任务弹窗：标题、描述、优先级、状态、指派人、截止日期；显示当前版本；冲突时说明“内容已被更新”。
4. 状态栏：当前连接状态、最后同步时间、在线人数（可选）。

**交互规则**：

- 创建/修改时提交期间禁用保存按钮，防重复提交；确认成功才将“已保存”状态展示给用户。
- 删除必须二次确认；错误时不提前从看板移除卡片。
- 冲突时给出“重新加载”和“取消”按钮，禁止无提示覆盖。
- 没有 WebSocket 时仍可通过手动刷新获取快照，此时不显示“实时同步正常”。
- 任务卡片可以通过状态选择器移动；拖拽属于 P1，不要因为视觉炫酷增加核心测试难度。

### 7.2 Vue 模块职责

- `useSessionStore`：保存用户昵称、token、过期状态。
- `useTaskStore`：权威快照、本地任务列表、boardSeq、错误状态。
- `websocketService`：连接、认证、断线重连、接收事件、缺口恢复。
- `taskApi`：封装 REST 请求，自动附带 token，统一处理 400/401/404/409。
- `TaskCard`、`TaskDialog`、`KanbanColumn`：纯展示与用户交互，通过 stores/actions 改数据。

---

## 8. 安全与可靠性

**默认安全边界**：本机或可信局域网，服务端 `server.address=127.0.0.1`；若在机房连接多台电脑，需改为局域网可访问的绑定地址，并设置 Origin 白名单、Windows 防火墙规则及数据库访问限制。

必做：

1. 后端使用 Bean Validation 并做长度、枚举、非法字符校验；服务端不信任前端。
2. REST 会话验证；WS 首消息认证；无效 token 禁止推送/执行操作。
3. 加入码通过环境变量提供（例如 `NETBOARD_JOIN_CODE`），数据库密码通过 `DB_PASSWORD` 注入；`application.yml` 禁止硬编码真实口令。
4. REST、WebSocket 限制消息大小和请求速率；单连接异常不能影响其他连接。
5. 校验 WebSocket Origin 白名单，禁止跨站随意连接；限制普通浏览器入口。
6. 跨网络部署必须使用 HTTPS/WSS；本机实验可用 HTTP/WS。
7. 防止 XSS：Vue 展示用户输入时默认按文本渲染，不对任务内容直接使用 `v-html`。
8. 错误日志不得输出 token、加入码、数据库密码，也不得泄露堆栈给用户页面。
9. 由 Flyway 管理迁移；危险的数据库清空/重建必须在手动确认后执行。

---

## 9. 开发步骤与运行命令

### 9.1 初始化（M0）

- 创建 Git 仓库，提交 `docs/SPEC.md`、`docs/TEST_CASES.md`。
- 确认 JDK 21、Maven、Node 24、MySQL 8.4 已安装并记录版本。
- 创建数据库 `netboard` 和最小权限账号；生产/演示口令不要写进仓库。
- 后端从 Spring Initializr 建立 Spring Boot 3.5.x Maven 项目，设置 **Java 21**；依赖：Spring Web、WebSocket、Data JPA、Validation、MySQL Driver、Flyway、Actuator（健康检查按需限定暴露）、Spring Boot Test。
- 前端通过 `npm create vue@latest`，启用 TypeScript、Pinia、Vitest；添加 Element Plus、Axios。

### 9.2 数据库示例命令（在授权的新测试实例上执行）

```sql
CREATE DATABASE IF NOT EXISTS netboard
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
-- 由开发者在本机设置最小权限用户及安全密码；不在文档保存真实凭据。
```

`application.yml` 基线示例（占位符必须由环境注入）：

```yaml
server:
  port: 8080
  address: 127.0.0.1
spring:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/netboard?useUnicode=true&characterEncoding=utf8&connectionTimeZone=UTC
    username: ${DB_USERNAME:netboard_app}
    password: ${DB_PASSWORD}
  jpa:
    hibernate:
      ddl-auto: validate
  flyway:
    enabled: true
netboard:
  join-code: ${NETBOARD_JOIN_CODE}
  allowed-origins: ${NETBOARD_ALLOWED_ORIGINS:http://localhost:5173}
```

> 这是配置示意；具体字段、数据库账号、连接池和 Flyway MySQL 适配依赖，按所选 Spring Boot 版本和运行环境核对。

### 9.3 日常启动

```powershell
# 终端 1：检查 Java 21 与后端测试
cd backend
java -version
mvn -version
.\mvnw.cmd test      # 如有 Maven Wrapper；否则 mvn test
.\mvnw.cmd spring-boot:run

# 终端 2：前端开发环境
cd frontend
npm ci
npm run dev
```

首次没有 lockfile 时先 `npm install` 生成并提交 `package-lock.json`，之后使用 `npm ci`。后端完成后可打包 `mvn clean package` 并通过 `java -jar target/xxx.jar` 启动。页面访问 `http://localhost:5173`；前端 Vite 将 `/api`、`/ws` 代理到 `localhost:8080`，需要验证 WS 代理的 Upgrade 配置。

### 9.4 部署与演示策略

- **本机多窗口演示**：MySQL + 后端 + 前端 dev server 均在一台电脑；使用两个浏览器窗口模拟两位用户。
- **局域网多设备演示**（非默认）：将绑定地址、Vite 访问地址、Origin 白名单和本机防火墙调整为可信局域网配置；数据库仍仅监听本地或受控内网，不对外直接开放 3306。
- **最终课程演示**：优先将前端 `npm run build` 的产物由 Spring Boot 静态资源服务，便于只启动一个 Java 后端进程；注意这是交付优化，不影响开发阶段前后端分离。

---

## 10. 开发阶段计划

### 10.1 分阶段任务计划（建议 18 天，单人每日约 2～3 小时）

| 阶段 | 天数 | 交付物 | 必须通过的门槛 |
|---|---:|---|---|
| M0 规格和环境 | 1–2 | 仓库、Java21 运行环境、规格表 | `java -version` 为 21；FR→TC 映射 |
| M1 后端基础 | 3–4 | Spring Boot 入口、Flyway、MySQL 连接、健康 API | 数据库自动迁移，健康检查通过 |
| M2 任务 REST | 5–7 | CRUD、Bean Validation、事务、错误码 | CRUD + 400/401/404 测试通过 |
| M3 并发控制 | 8–9 | `@Version`、boardSeq、409 | 30 次冲突重复测试全部满足“一成一冲突” |
| M4 WebSocket | 10–11 | 连接鉴权、广播、序号、心跳/断开 | 双客户端实时同步、未授权不能接收 |
| M5 Vue 页面 | 12–14 | 加入页面、三列看板、编辑/删除弹窗 | 双窗口全部主流程可演示 |
| M6 异常恢复 | 15 | 重连、全量快照、错误提示 | 断线恢复、重启恢复 |
| M7 集成与性能 | 16–17 | 自动化测试、压测、报告 | 关键 P0 全绿，性能留证据 |
| M8 汇报交付 | 18 | README、报告、PPT、截图、仓库 | 可复现启动流程与完整交付物 |

开发时优先完成 P0；P1 功能在核心网络与测试完成后再追加。版本冲突、实时广播、断线同步、数据库持久化和验证报告属于必做项。

### 10.2 规格变更管理

任何变更填写 `docs/ADR/` 记录：日期、原因、备选方案、对网络协议/接口/数据库/测试的影响。例：从“纯 Java TCP + Swing + JSON”变更为“Java 21 + Spring Boot + Vue 3 + WebSocket + MySQL”属于架构级变更，本文相关章节需同步更新，不能只替换 `java.version` 而保留旧 TCP 命令。

---

## 11. 测试与验收设计

### 11.1 自动化测试分层

- **单元测试（JUnit 5）**：校验规则、TaskService 纯逻辑、序号比较、会话过期计算。
- **后端集成测试**：Spring Boot Test + MockMvc + MySQL（建议 Testcontainers 或隔离测试数据库），验证真实 SQL 事务、`@Version` 和 API 响应。
- **WebSocket 集成测试**：连接与鉴权、事件广播、异常断开、顺序缺口与快照同步。
- **前端测试（Vitest）**：Pinia store、任务卡片、冲突弹窗、状态切换。
- **端到端测试（Playwright）**：两个浏览器上下文 A/B，检查不刷新实时同步和并发冲突。
- **性能测试**：10 客户端、每客户端 20 次互不冲突操作，记录成功率与 p50/p95。

### 11.2 测试用例矩阵（核心 P0）

| 测试 ID | 关联需求 | 输入/操作 | 预期结果 | 证据类型 |
|---|---|---|---|---|
| TC-01 | FR-01/NFR-01 | JDK 21 启动后端 + MySQL | 服务健康，迁移完成 | 命令日志 |
| TC-02 | FR-02 | 正确加入码与合法昵称 | 200 + token | API 记录 |
| TC-03 | FR-02/12 | 错误加入码 | 401，不创建会话 | API 记录 |
| TC-04 | FR-03 | 新用户 GET 全量快照 | 任务和 boardSeq 一致 | API 记录 |
| TC-05 | FR-04 | 创建合法任务 | 201 + version=1 | 自动测试 |
| TC-06 | FR-04/12 | 空标题或过长标题 | 400，数据库未新增 | 自动测试 |
| TC-07 | FR-05 | 使用正确 expectedVersion 修改 | 200，版本递增 1 | 自动测试 |
| TC-08 | FR-06 | TODO → DOING → DONE | 每次正确持久化并更新 | 自动测试 |
| TC-09 | FR-07 | 正确版本删除任务 | 204，其他客户端移除 | 双窗口录像 |
| TC-10 | FR-08 | A 创建任务，B 保持在线 | B ≤2 秒内自动出现 | E2E+计时 |
| TC-11 | FR-09 | A/B 都持有 version=1，依次提交 | 一次 200、一次 409 | 自动测试 |
| TC-12 | FR-09 | 重复执行并发冲突 30 次 | 每轮仅一次旧版本写成功 | 测试日志 |
| TC-13 | FR-10 | B 关闭 WebSocket 后重连 | 自动同步最新任务快照 | E2E/手测 |
| TC-14 | FR-11 | 创建后正常重启后端 | MySQL 数据、版本、序号保持 | SQL+截图 |
| TC-15 | FR-12 | 不存在 taskId | 404 明确错误码 | 自动测试 |
| TC-16 | FR-02/NFR-06 | 未认证 WS 订阅 | 不推送任务，超时关闭 | WS 测试 |
| TC-17 | FR-08 | 丢失事件造成 boardSeq 缺口 | 重拉快照，一致性恢复 | 前端单测 |
| TC-18 | NFR-06 | 畸形 JSON、超大 WS 消息 | 单连接拒绝，服务仍正常 | 安全测试 |
| TC-19 | NFR-07 | 模拟 DB 失败/事务回滚 | 不回成功、不推进 boardSeq | 集成测试 |
| TC-20 | NFR-05 | 10 客户端各 20 次变更 | 真实采样并与阈值比较 | 压测报告 |
| TC-21 | NFR-09 | 检查日志和 Git 变更 | 无密码、token、真实加入码 | 审查记录 |
| TC-22 | FR-08 | A/B 不同浏览器上下文 | B 收到 A 的事件，不依赖手动刷新 | Playwright |
| TC-23 | FR-05 | 重复/过期事件 | 旧序号被忽略，不回滚视图 | 前端单测 |
| TC-24 | NFR-10 | 1366x768 浏览器打开页面 | 表单和关键按钮可操作 | 截图 |

**通过判定**：所有 P0 项须在真实运行环境执行并通过。性能未达标时记录实测数字、原因和整改计划。

### 11.3 关键双人冲突验收步骤

1. 建立同一任务 `version=1`，分别在 A/B 打开编辑框，保留相同旧版本。
2. A 将标题改为“第一版”，提交 `expectedVersion=1`；成功后 DB 版本为 2。
3. B 提交不同标题，仍携带 `expectedVersion=1`。
4. 验证 B 返回 HTTP 409；DB 标题仍是 A 的版本，序号只因 A 成功增加 1。
5. B 点击加载最新内容，获取版本 2 后再修改，才能成功变为版本 3。

### 11.4 关键广播/断线验收步骤

1. A/B 都已加入看板且已通过 WS AUTH；B 页面维持打开。
2. A 创建任务，B 不手动刷新，观察 B 出现新卡片并记录延迟。
3. B 断开 WebSocket；A 连续修改该任务两次。
4. B 恢复连接，重拉 MySQL 最新快照，应看到最后修改内容和一致的 `boardSeq`。
5. 重启后端，重新打开 A/B，应能显示同样的任务。

### 11.5 测试报告占位格式

```markdown
# NetBoard 测试报告

- 日期：
- 执行人：
- Git commit：
- 操作系统：
- JDK：21.x
- Spring Boot：
- MySQL：
- Node.js：
- 浏览器：
- 测试命令：
- 通过/失败：
- p50/p95（单位 ms）：
- 已发现缺陷：
- 对应日志和截图路径：
```

---

## 12. 课程报告和 PPT 方案

### 12.1 课程报告结构（建议 12～18 页）

1. 摘要、项目背景、选题意义。
2. 课程要求映射、功能需求、非功能需求、MVP 边界。
3. 方案论证：原生 Socket vs Spring WebSocket；为什么选 Java 21 + Web 全栈。
4. 总体架构、前后端接口、MySQL ER 图、WebSocket 事件流程。
5. 核心技术实现：HTTP/WS、乐观锁、事务、广播、断线恢复。
6. 工程过程：规格文档、阶段任务拆分、缺陷修复实例。
7. 验证：自动化、双窗口、异常输入、版本冲突、重启恢复、性能结果。
8. 问题与不足：单实例限制、内存会话、不保证持久广播、HTTP/WS 演示边界。
9. 总结、未来扩展、参考资料、Git 仓库及关键截图。

### 12.2 PPT 提纲（建议 10 页）

| 页 | 标题 | 展示重点 |
|---|---|---|
| 1 | NetBoard 项目介绍 | 一句话目标与主界面截图 |
| 2 | 需求与使用场景 | 小组协作痛点、MVP 边界 |
| 3 | 技术栈 | Java 21 / Boot / Vue / WS / MySQL |
| 4 | 架构与网络原理 | HTTP + WebSocket 在 TCP 上的通信链路 |
| 5 | 数据模型和 REST | Task、version、boardSeq、API |
| 6 | 多客户端同步 | 事件广播和断线重连时序图 |
| 7 | 并发冲突解决 | 两客户端 200/409 演示 |
| 8 | 工程过程 | 规格驱动、阶段划分、Git 提交记录 |
| 9 | 测试和性能 | 自动化数量、p95 和真实截图 |
| 10 | 成果总结与不足 | 已完成内容和后续计划 |

### 12.3 截图清单与命名

```text
01_JDK21_环境核验.png
02_MySQL_Flyway_迁移成功.png
03_后端_健康检查.png
04_前端_任务看板.png
05_双浏览器_实时同步.png
06_并发冲突_409提示.png
07_断线重连_同步恢复.png
08_重启后_MySQL数据仍在.png
09_后端自动化测试.png
10_性能压测统计.png
```

课程汇报直接打开两个不同用户会话展示真实行为，不只放静态原型图。

---

## 13. 风险清单与应对

| 风险 | 后果 | 控制措施 |
|---|---|---|
| 前端和后端同时引入学习成本 | 工期增长 | 优先完成 REST 和核心并发，再搭 Vue |
| WebSocket 推送早于/晚于 HTTP 快照 | UI 状态倒退 | 使用 boardSeq + 缓存事件 + 缺口重拉 |
| 两人修改相同任务产生覆盖 | 丢失更新 | expectedVersion + JPA/SQL 乐观控制 + 409 |
| 事务未提交就推送 | 浏览器看到不真实变更 | 提交后再广播，回滚不发送 |
| MySQL 配置不统一 | 无法复现 | Flyway + `.env.example` + 环境检查 |
| 断线后漏事件 | 视图不一致 | 重连后全量快照，不承诺可靠投递 |
| 架构或数据库被随意改动 | 验收失败/数据丢失 | 变更写入 ADR，按阶段检查 |
| 未加密的实验室连接 | 凭据可能被窃听 | 默认 localhost，仅可信局域网演示，外网 HTTPS/WSS |
| 时间不足 | 核心功能不全 | 删 P1，不删核心网络和测试 |

---

## 14. 最终验收（Go / No-Go）

**Go 条件（全部满足）**：

- [ ] 本项目后端始终使用 **Java 21** 编译、测试和运行。
- [ ] 使用 Spring Boot + Vue 3 + WebSocket + MySQL，而不是旧版 Swing + JSON 快照。
- [ ] 两个浏览器能加入同一看板，CRUD 和三列看板正常。
- [ ] A 的变更能自动出现在 B；不依赖 B 手动刷新。
- [ ] 同一旧版本并发写入只允许一个成功，其余 409。
- [ ] 断开/重连后能恢复与 MySQL 一致的快照。
- [ ] 重启后端后任务、版本与 boardSeq 不丢失。
- [ ] 未认证用户不能读取任务或订阅推送。
- [ ] 自动化测试日志、性能数据与截图齐备。
- [ ] 无敏感凭证进入 Git。
- [ ] 课程报告 + PPT 覆盖需求、设计、实现和测试。

**No-Go 条件（任一发生需修复）**：保存旧版本悄悄覆盖；事务失败却向浏览器报告成功；核心功能仅存在静态原型；页面能打开但没有 WebSocket 广播；MySQL 重启后丢失已提交数据。

---

## 15. 开工顺序（最终执行版）

1. 将本文件放到仓库 `docs/SPEC.md`。
2. 固定 **JDK 21**，记录 `java -version`、`mvn -version`；创建最小仓库。
3. 执行 **M0**：核对规格、环境、目录和测试映射。
4. 依 M1～M8 一阶段一阶段开发，必须先过测试门禁再进入下一步。
5. 完成后用两浏览器演示广播、409、重连和重启恢复。
6. 汇总运行截图与日志，撰写课程报告、PPT、README 和 Git 发布说明。

### 15.1 项目版本变更说明

| 版本 | 核心架构 | 备注 |
|---|---|---|
| v1.0 原始规划 | Java 17 + 原生 TCP + Swing + JSON 文件 | 已被 v2.0 替换 |
| **v2.0 当前规划** | **Java 21 + Spring Boot 3.5.x + Vue 3 + WebSocket + MySQL 8.4** | **当前开发与验收基线** |

**最终提示**：以上规格、接口示例和目录是本项目的设计约束，工程实现后通过编译、集成测试和浏览器操作验证。
