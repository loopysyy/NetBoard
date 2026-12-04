// TC-20 轻量并发压测：10 个会话 × 20 次写操作，统计成功率和延迟分位。
// 用法：node scripts/perf-check.mjs [baseUrl]
const base = (process.argv[2] || 'http://127.0.0.1:8081').replace(/\/$/, '');
const joinCode = process.env.NETBOARD_JOIN_CODE;
if (!joinCode) {
  console.error('缺少 NETBOARD_JOIN_CODE：请先加载 .env（. scripts/env.ps1）或手动设置环境变量。');
  process.exit(1);
}
const sessions = 10;
const opsPerSession = 20;

async function request(path, { method = 'GET', token, body } = {}) {
  const started = performance.now();
  const res = await fetch(base + path, {
    method,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const elapsed = performance.now() - started;
  let payload = null;
  try {
    payload = res.status === 204 ? null : await res.json();
  } catch {
    /* ignore */
  }
  return { status: res.status, payload, elapsed };
}

async function main() {
  const tokens = [];
  for (let i = 0; i < sessions; i += 1) {
    const res = await request('/api/session/join', {
      method: 'POST',
      body: { nickname: `压测用户${i + 1}`, joinCode },
    });
    if (res.status !== 200) {
      throw new Error(`join failed ${res.status}: ${JSON.stringify(res.payload)}`);
    }
    tokens.push(res.payload.token);
  }

  const latencies = [];
  const failures = [];
  let created = 0;

  const workers = tokens.map(async (token, index) => {
    for (let n = 0; n < opsPerSession; n += 1) {
      // 写操作交替进行：创建 → 更新 → 删除，保证每次请求都落到数据库事务。
      const create = await request('/api/tasks', {
        method: 'POST',
        token,
        body: {
          title: `压测-${index + 1}-${n + 1}`,
          description: 'TC-20 并发写入检查',
          status: 'TODO',
          priority: n % 3 === 0 ? 'HIGH' : n % 3 === 1 ? 'MEDIUM' : 'LOW',
          assignee: `压测用户${index + 1}`,
        },
      });
      latencies.push(create.elapsed);
      if (create.status !== 201) {
        failures.push(['create', create.status]);
        continue;
      }
      created += 1;
      const task = create.payload.task;
      const update = await request(`/api/tasks/${task.id}`, {
        method: 'PATCH',
        token,
        body: { expectedVersion: task.version, changes: { status: 'DOING' } },
      });
      latencies.push(update.elapsed);
      if (update.status !== 200) {
        failures.push(['update', update.status]);
        continue;
      }
      const remove = await request(
        `/api/tasks/${task.id}?expectedVersion=${update.payload.task.version}`,
        { method: 'DELETE', token },
      );
      latencies.push(remove.elapsed);
      if (remove.status !== 204) {
        failures.push(['delete', remove.status]);
      }
    }
  });

  const startedAll = performance.now();
  await Promise.all(workers);
  const wall = performance.now() - startedAll;

  latencies.sort((a, b) => a - b);
  const pick = (p) => latencies[Math.min(latencies.length - 1, Math.floor(latencies.length * p))];
  const total = sessions * opsPerSession * 3;

  console.log(JSON.stringify({
    base,
    sessions,
    opsPerSession,
    totalRequests: total,
    succeededPlannedTasks: created,
    failures: failures.length ? failures.slice(0, 10) : 0,
    wallMs: Math.round(wall),
    requestsPerSecond: Math.round((latencies.length / wall) * 1000),
    p50Ms: Math.round(pick(0.5)),
    p95Ms: Math.round(pick(0.95)),
    maxMs: Math.round(latencies[latencies.length - 1]),
  }, null, 2));
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});