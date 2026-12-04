// TC-10 / TC-22：两个独立 WebSocket 会话都能在同一事务提交后收到任务事件。
// 用法：node scripts/ws-broadcast-check.mjs [baseUrl]
const base = (process.argv[2] || 'http://127.0.0.1:8081').replace(/\/$/, '');
const wsBase = base.replace(/^http/, 'ws');
const joinCode = process.env.NETBOARD_JOIN_CODE;
if (!joinCode) {
  console.error('缺少 NETBOARD_JOIN_CODE：请先加载 .env（. scripts/env.ps1）或手动设置环境变量。');
  process.exit(1);
}

async function api(path, { method = 'GET', token, body } = {}) {
  const res = await fetch(base + path, {
    method,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  return { status: res.status, payload: res.status === 204 ? null : await res.json() };
}

function connectAndAuth(token, nickname) {
  return new Promise((resolve, reject) => {
    const socket = new WebSocket(`${wsBase}/ws`);
    const events = [];
    const timer = setTimeout(() => reject(new Error(`${nickname} 在 8 秒内没有收到 AUTH_OK`)), 8000);
    socket.addEventListener('open', () => {
      socket.send(JSON.stringify({ type: 'AUTH', token }));
    });
    socket.addEventListener('message', (event) => {
      const message = JSON.parse(event.data);
      events.push(message);
      if (message.type === 'AUTH_OK') {
        clearTimeout(timer);
        resolve({ socket, events });
      }
    });
    socket.addEventListener('error', () => reject(new Error(`${nickname} WebSocket 连接失败`)));
  });
}

function waitFor(events, type, timeoutMs = 5000) {
  return new Promise((resolve, reject) => {
    const started = Date.now();
    const timer = setInterval(() => {
      const found = events.find((message) => message.type === type);
      if (found) {
        clearInterval(timer);
        resolve(found);
      } else if (Date.now() - started > timeoutMs) {
        clearInterval(timer);
        reject(new Error(`等待 ${type} 超时，已收到：${events.map((m) => m.type).join(',')}`));
      }
    }, 50);
  });
}

async function main() {
  const [a, b] = await Promise.all([
    api('/api/session/join', { method: 'POST', body: { nickname: '浏览器A', joinCode } }),
    api('/api/session/join', { method: 'POST', body: { nickname: '浏览器B', joinCode } }),
  ]);
  if (a.status !== 200 || b.status !== 200) {
    throw new Error(`join failed: A=${a.status} B=${b.status}`);
  }

  const [clientA, clientB] = await Promise.all([
    connectAndAuth(a.payload.token, 'A'),
    connectAndAuth(b.payload.token, 'B'),
  ]);

  const created = await api('/api/tasks', {
    method: 'POST',
    token: a.payload.token,
    body: { title: 'TC-10 双客户端广播验证', priority: 'HIGH', status: 'TODO' },
  });
  if (created.status !== 201) {
    throw new Error(`create failed: ${created.status}`);
  }
  const task = created.payload.task;

  const [eventA, eventB] = await Promise.all([
    waitFor(clientA.events, 'TASK_CREATED'),
    waitFor(clientB.events, 'TASK_CREATED'),
  ]);

  const deleted = await api(`/api/tasks/${task.id}?expectedVersion=${task.version}`, {
    method: 'DELETE',
    token: a.payload.token,
  });

  clientA.socket.close();
  clientB.socket.close();

  console.log(JSON.stringify({
    createdStatus: created.status,
    taskId: task.id,
    aReceived: eventA.type,
    bReceived: eventB.type,
    sameBoardSeq: eventA.boardSeq === eventB.boardSeq,
    boardSeq: eventA.boardSeq,
    sameEventId: eventA.eventId === eventB.eventId,
    cleanupDeleteStatus: deleted.status,
  }, null, 2));
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});