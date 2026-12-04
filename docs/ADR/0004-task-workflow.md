# ADR-0004：任务流转采用「认领 — 提交审核 — 通过/打回」

- 状态：已采纳
- 日期：2026-11-21
- 关联：`docs/API-V2.md`、`docs/ADR/0002-add-review-status.md`、`docs/ADR/0003-rbac-and-approval.md`

## 背景

v2 的权限模型允许成员对被指派给自己的任务修改 `status` 与 `progress`，但缺少明确的协作流程：

- 管理员建任务后直接指派，成员只能被动接受，无法体现“待处理任务由成员认领”的分工；
- 成员可以把任务直接改成 `DONE`，绕开质量把关；
- `REVIEW` 列存在，但没有定义谁在什么条件下把任务放进去、谁负责放行。

用户明确要求：管理员创建任务放入「待处理」，成员认领后进入「进行中」，完成后提交管理员审核；不合格打回，合格由管理员放入「已完成」，并且每个动作都要有具体按钮。

## 决策

引入三个显式流转接口，状态只能由这些接口推进，普通 `PATCH` 不再允许成员改 `status`：

| 动作 | 接口 | 角色 | 前置条件 | 结果 |
|---|---|---|---|---|
| 认领 | `POST /api/tasks/{id}/claim?expectedVersion=N` | MEMBER | `TODO` 且无负责人 | 负责人=自己，`DOING`，`progress=0` |
| 提交审核 | `POST /api/tasks/{id}/submit?expectedVersion=N` | 负责人 | `DOING` 且 `progress=100` | `REVIEW` |
| 通过 | `POST /api/tasks/{id}/review`（`approved=true`） | ADMIN | `REVIEW` | `DONE` |
| 打回 | `POST /api/tasks/{id}/review`（`approved=false`，可带 `comment`） | ADMIN | `REVIEW` | `DOING`，原因写成管理员评论 |

实现要点：

- 条件更新同时匹配 `id + version + status`，并发下只有一个请求成功，失败返回 409 `TASK_STATE_INVALID`（附 `details.currentTask`），与 `VERSION_CONFLICT` 区分；
- 每次流转都在同一事务内取 `boardSeq`、写审计（`TASK_CLAIMED`/`TASK_SUBMITTED`/`TASK_APPROVED`/`TASK_REJECTED`），提交后再广播 `TASK_UPDATED`，保证顺序与实时性；
- 成员 `PATCH` 只允许 `progress`，提交 `status` 返回 403 `FIELD_FORBIDDEN`，防止绕过审核；
- 前端在卡片和详情抽屉都提供按钮：待认领 → 「认领任务」，本人进行中 → 「提交审核」（未到 100% 禁用），管理员待审核 → 「通过」「打回」，打回弹窗要求填写原因。

## 后果

正面：

- 流程与职责清晰：管理员负责编排队列与质量门禁，成员负责认领与推进；
- 按钮即入口，课堂演示不需要解释“先 PATCH 什么再 PATCH 什么”；
- 所有流转有审计和评论，打回原因对成员可见。

代价与边界：

- 成员不能自行把任务标记完成，必须经过管理员，这是有意的约束；
- 管理员仍可直接编辑状态（用于纠错），因此在前端对管理员保留编辑入口；
- 任务流转新增 3 个接口与 1 个错误码，需要测试覆盖（已有 `WorkflowTest` 9 例）。

## 备选方案

- **A. 只在前端约束**：成员通过 PATCH 改状态，前端不显示“完成”按钮。实现最省事，但直接调接口即可绕过，否决。
- **B. 引入通用状态机表**：把允许的流转配置化。灵活但对单看板项目过重，且课程设计需要可读性，暂不采用。
- **C. 由成员提交后直接 DONE，管理员只做事后审计**：弱化质量门禁，与用户“合格才放入已完成”的要求不符，否决。