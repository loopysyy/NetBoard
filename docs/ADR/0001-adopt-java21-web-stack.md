# ADR-0001：采用 Java 21 全栈 Web 架构

- 日期：2026-11-21
- 状态：已作为需求规格基线
- 决策：Java 21 + Spring Boot 3.5.x + Vue 3 + TypeScript + WebSocket + MySQL 8.4。
- 原因：满足 Java 网络编程课程的 HTTP/WS、并发控制、事务和多端同步展示，同时提供更接近真实产品的 Web UI。
- 放弃：原生 TCP 自定义分帧、Swing GUI、JSON 文件为主存储。
- 影响：REST/WS 两条链路、关系数据库迁移、前后端各自构建、端到端测试与安全边界均需要重新实现和验收。
- 风险：开发范围比单体 Swing 更大，因此限制在单看板 MVP。
