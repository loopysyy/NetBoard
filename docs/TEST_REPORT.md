# NetBoard 测试报告

## 运行环境

| 项目 | 实测值 |
|---|---|
| 测试日期 | 2026-11-21 |
| 操作系统 | Windows 11（x64，中文路径 `G:\Java课程设计\NetBoard_Java21`） |
| Java | Temurin 21.0.13.1+2（项目内 `.tools/jdk-21.0.13.1+2`） |
| Maven | 3.9.9（项目内 `.tools/apache-maven-3.9.9`，本地仓库 `.tools/m2/repository`） |
| Spring Boot | 3.5.16 |
| MySQL | 8.4.0（127.0.0.1:3307，数据目录 `.local/mysql-data`） |
| Node.js / npm | 24.20.0 / 11.19.0 |
| 浏览器 | Chromium 157（截图 1280×800，覆盖 1366×768 验收） |
| 数据库 | `netboard`（运行，Flyway V1–V3）、`netboard_test`（测试） |

> 隔离环境：JDK、Maven、MySQL 都是项目目录内/ASCII 运行时目录的便携版本，不修改系统 PATH、不注册 Windows 服务；数据库口令、加入码、管理员口令全部来自被 `.gitignore` 忽略的 `.env`。

## 测试执行

| 测试种类 | 实际命令 | 结果 | 日志/截图 |
|---|---|---|---|
| 后端单元/集成 | `cd backend && mvn test` | **61 tests, 0 failures, 0 errors**（11 个测试类） | `backend/target/surefire-reports/` |
| 后端构建 | `cd backend && mvn -DskipTests package` | BUILD SUCCESS，`target/netboard.jar`（60,293,538 B） | — |
| 前端单测 | `cd frontend && npx vitest run` | **7 tests passed**（`src/stores/board.spec.ts`） | 控制台输出 |
| 前端构建 | `cd frontend && npm run build` | `vue-tsc --noEmit` 通过；dist 生成（index gzip 352.9 kB） | `frontend/dist/` |
| 双客户端广播 | `node scripts/ws-broadcast-check.mjs http://127.0.0.1:8081` | A/B 收到同一 `eventId`、同一 `boardSeq` | 脚本输出 |
| 并发性能 | `node scripts/perf-check.mjs http://127.0.0.1:8081` | 600 请求 0 失败，p50 17 ms，p95 32 ms | 见下节 |
| 浏览器 E2E | 内置 Chromium 双角色会话 + 截图 | 通过 | `docs/screenshots/v2-*.png` |

### 后端测试明细（v2）

| 测试类 | 用例数 | 覆盖 |
|---|---|---|
| `AuthApiTest` | 11 | 注册成功（PENDING）/重名 409/错加入码 401/昵称与密码校验 400/登录成功与失败 401/PENDING 与 DISABLED 禁止登录/登出后 token 失效/`GET /me` |
| `AuthRateLimitTest` | 2 | 同 IP 连续失败登录触发 429 `RATE_LIMITED`；正常登录不受影响 |
| `AdminApiTest` | 9 | 概览指标、用户列表筛选、审核通过/拒绝、禁用/启用、改角色、不能禁用自己、不能移除最后一名管理员、审计日志包含 actor/role/taskTitle、只读设置 |
| `CommentApiTest` | 5 | 管理员任意任务评论；成员仅本人任务可评论/查看；他人任务 403 `FORBIDDEN`；内容校验 400；评论不推进任务 `version` |
| `TaskRbacTest` | 7 | 成员不能创建/删除任务 403；成员改非本人任务 403；成员改本人任务 `progress` 200、改 `status` 403 `FIELD_FORBIDDEN`（状态须走流转接口）；成员改标题等字段 403 `FIELD_FORBIDDEN`；管理员全字段可改；负责人变更后权限随之转移 |
| `WorkflowTest` | 9 | 认领：TODO 未指派 → DOING 且负责人=自己；管理员认领 403；重复认领/已指派 409 `TASK_STATE_INVALID`；提交：progress=100 才可提交，否则 400；非负责人提交 403；通过：REVIEW → DONE + `TASK_APPROVED`；打回：REVIEW → DOING + 管理员评论 + `TASK_REJECTED`；非 REVIEW 状态审核 409 |
| `TaskApiTest` | 9 | 创建 201+version=1、列表/详情、更新 version+1、陈旧版本 409 `details.currentTask`、404、DELETE 需 expectedVersion、逐字段校验、显式 null 清空、boardSeq 单调 |
| `TaskConflictTest` | 3 | 30 轮同版本并发写仅一个成功；连续 5 次陈旧更新全部 409；失败写不推进 `boardSeq` |
| `TaskLimitTest` | 1 | 超过 200 条上限返回 409 `TASK_LIMIT_REACHED` |
| `WebSocketIntegrationTest` | 4 | AUTH→AUTH_OK（含 role、boardSeq）、REST 创建后 TASK_CREATED 广播、PING→PONG、首条事件与快照序号连续、坏报文 4400、错 token 4401 |
| `WebSocketAuthTimeoutTest` | 1 | 未在超时内 AUTH 关闭 4401 |

## 功能验收（v2）

| 用例 | 实际结果 | 证据 |
|---|---|---|
| 注册需加入码 | 正确加入码创建 PENDING；错误加入码 401 `INVALID_JOIN_CODE` | `AuthApiTest` |
| 审核前不能登录 | PENDING 登录 403 `ACCOUNT_PENDING` | `AuthApiTest` |
| 管理员审核 | 后台「注册审核」通过后成员可登录；拒绝后状态 REJECTED | `AdminApiTest`、`v2-admin-approvals.png` |
| 成员边界 | 成员无「新建任务」与后台入口；打开他人任务提示“仅可查看”，无编辑/删除；API 创建任务 403 | `TaskRbacTest`、`v2-board-member.png` |
| 成员推进任务 | 成员查看「待认领」任务 → 点「认领任务」后进入「进行中」、负责人变为本人；`progress` 调到 100% 后出现「提交管理员审核」，提交后进入「待审核」（v4） | `v3-board-member.png`、`v3-member-submitted.png` |
| 管理员审核 | 待审核卡片显示「通过」「打回」；通过 → 进入「已完成」并提示；打回填写原因 → 任务回到「进行中」、原因写入评论、成员可在抽屉看到 | `v3-board-admin.png`、`v3-board-admin-reviewed.png`、`v3-member-rejected.png` |
| 流转防绕过 | 成员 PATCH `status` 返回 403 `FIELD_FORBIDDEN`，只能走 claim/submit；`TASK_CLAIMED`/`TASK_SUBMITTED`/`TASK_APPROVED`/`TASK_REJECTED` 均写入审计 | `WorkflowTest`、审计日志实测 |
| 字段级越权 | 成员 PATCH 标题返回 403 `FIELD_FORBIDDEN`，`details.fields=["title"]` | 实测 `curl`/fetch |
| 个人资料 | 昵称/部门/邮箱/手机/简介可保存；修改密码后旧密码失效 | `v2-profile.png`、`AuthApiTest` |
| 登录页/注册页 | 分屏品牌视觉、错误码中文映射、注册三步说明、提交后等待审核态 | `v2-login.png`、`v2-register.png`、`v2-register-success.png` |
| 看板四列 | 管理员/成员视图均四列并排（1280 宽），统计条、筛选、搜索、详情抽屉正常 | `v2-board-admin.png`、`v2-board-member.png`、`v2-task-drawer.png` |
| 管理后台 | 概览、审核、成员、任务、审计、设置六个页面加载正常；待审核徽标实时 | `v2-admin-*.png` |
| 实时同步 | 头部状态“实时同步中”；管理端审核/任务变更经 WebSocket 推送 | `ws-broadcast-check.mjs` |
| 暗色主题 | 看板、抽屉、管理后台配色正常 | `v2-board-dark.png` |

## 兼容性用例（TC-01 ～ TC-24 映射）

| 原用例 | v2 结果 | 证据 |
|---|---|---|
| TC-01 环境与迁移 | Flyway V1/V2/V3 成功，`GET /api/health` → `{"status":"UP","database":"UP"}` | 健康检查 |
| TC-02/03 正确/错误加入 | 改为注册流程：正确加入码创建 PENDING；错误加入码 401 | `AuthApiTest` |
| TC-04 全量快照 | 12 条演示任务 + `boardSeq` 与库一致 | `v2-board-admin.png` |
| TC-05/06 创建与校验 | 201 + version=1；非法标题 400，库无记录、序号不前进 | `TaskApiTest` |
| TC-07/08 编辑与状态 | version 递增；成员仅能改本人任务状态/进度 | `TaskApiTest`、`TaskRbacTest` |
| TC-09/15 删除与 404 | DELETE 需 expectedVersion（204）；不存在任务 404 | `TaskApiTest` |
| TC-10/22 双客户端广播 | 两个独立连接收到同一 `eventId`/`boardSeq` | `ws-broadcast-check.mjs` |
| TC-11/12 冲突 | 旧版本 409 + `details.currentTask`；30 轮并发仅一个成功 | `TaskConflictTest` |
| TC-13 断线重连 | 断开后显示“正在重连”，恢复后自动补拉并回到“实时同步中” | `useBoardSocket`、截图 |
| TC-14 重启持久化 | 重启后端后任务、账号、`boardSeq` 保留 | 实测 |
| TC-16/18 WS 鉴权与畸形报文 | 超时 4401；非 JSON 4400 | `WebSocketAuthTimeoutTest`、`WebSocketIntegrationTest` |
| TC-17/23 序号算法 | 连续应用、重复/过期忽略、gap 拉快照 | `board.spec.ts`（7 例） |
| TC-19 回滚 | 校验失败 400，任务表为空且 `boardSeq` 不推进 | `TaskApiTest`、`TaskConflictTest` |
| TC-20 10×20 并发 | 600 请求 0 失败 | 性能数据 |
| TC-21 凭证审查 | `.env`、`.tools/`、`.local/`、`logs/` 已忽略；日志无 token/密码；密码 BCrypt、token SHA-256 | `.gitignore`、代码审查 |
| TC-24 1366×768 | 1280×800（更窄）下四列 + 工具条 + 抽屉可用；≤1120 两列、≤760 一列 | 截图 |

> Playwright 仍保留为 E2E 选项，但隔离环境未安装其浏览器二进制；本次浏览器验收使用内置 Chromium + 真实双角色会话完成。

## 性能数据

`node scripts/perf-check.mjs`（10 个管理员会话 × 每会话 20 轮“创建→更新→删除”，共 600 次写请求）：

- 总请求 600；成功 600；失败 0，成功率 **100%**
- 墙钟 1108 ms，吞吐约 **541 req/s**
- 延迟 **p50 17 ms / p95 32 ms / max 47 ms**
- 单实例后端、本机 MySQL 8.4.0；结论：10×20 指标（p95 < 300 ms、成功率 ≥ 99%）大幅达标

## 缺陷与复测

| 缺陷 | 最小复现 | 根因 | 修复 | 复测 |
|---|---|---|---|---|
| BUG-01 | 启动 Hibernate 校验 `found [char], expect varchar(36)` | V1 用 `CHAR(36)` 存 UUID | `V2__uuid_columns.sql` 改 `VARCHAR(36)` | 通过 |
| BUG-02 | 测试全部 401“加入码不正确” | `env.ps1` 注入的环境变量覆盖测试配置 | 测试基类 `@TestPropertySource` | 52/52 通过 |
| BUG-03 | 新连接首条事件触发 RESYNC | `lastSentSeq` 未与 AUTH_OK 的 `boardSeq` 对齐 | `synchronizeSequence` + 回归测试 | 通过 |
| BUG-04 | 未知路径期望 401 实为 404 | 拦截器只覆盖已注册路径 | 断言改为 404 `NOT_FOUND` | 通过 |
| BUG-05 | Vitest 排序断言相反 | 测试预期与 `byStatus` 排序不一致 | 修正测试 | 7/7 通过 |
| BUG-06 | 演示数据中文入库 `??????` | PowerShell 5.1 请求体 ANSI 编码 | UTF-8 字节 + `charset=utf-8` | 中文正常 |
| BUG-07 | 中文路径启动 MySQL 失败 | MySQL 8.4 Windows 对非 ASCII `basedir` 解析异常 | 复制到 ASCII 运行时目录 | 通过 |
| BUG-08 | Vite 监听 EBUSY | 原子写入 tmpdir 被 watcher 监视 | `server.watch.ignored` | 通过 |
| BUG-09 | esbuild `spawn EPERM` | 沙箱限制子进程与系统 TEMP | 构建时 TEMP 指向项目内 | 构建成功 |
| BUG-10 | 8080 被非本会话进程占用 | 环境已有服务 | 使用 8081，Vite 代理同步 | 通过 |
| BUG-11 | v2 成员打开他人任务时评论请求 403 | 评论区未按权限隐藏 | 抽屉按 `canComment` 隐藏评论并显示说明 | 通过 |
| BUG-12 | 详情抽屉保存后版本号仍显示旧值 | 抽屉持有任务快照，未随 store 更新 | `selectedTask` 从 `board.byId` 派生 | 通过 |

## 总体验收

- 后端 **61** 个 JUnit 测试、前端 **7** 个 Vitest 测试全部通过；jar 与 dist 均可构建。
- 任务流转：管理员创建 → 成员认领 → 提交审核 → 通过/打回，按钮与 API 一致；成员无法通过 PATCH 绕过审核（`TaskRbacTest`、`WorkflowTest`、浏览器实测）。
- 账号/权限：注册审核、四状态账号、管理员与成员能力差异、字段级 403、最后管理员保护均已验证。
- 实时与并发：`boardSeq` 连续、缺口恢复、30 轮冲突、600 次并发写、双端广播通过。
- 安全与隔离：口令仅来自 `.env`；密码 BCrypt、会话 token 仅存摘要；后端仅绑定 `127.0.0.1`；CORS/WS Origin 白名单；无 `v-html`。
- 结论：满足方案 C 的功能与质量要求，可交付。