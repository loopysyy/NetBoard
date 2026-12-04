import { onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { useBoardStore } from '../stores/board'
import type { PresenceMember, WsEnvelope } from '../types'

const RECONNECT_DELAYS = [1000, 2000, 4000, 8000, 10000]
const HEARTBEAT_INTERVAL = 25_000

export function useBoardSocket() {
  const auth = useAuthStore()
  const board = useBoardStore()
  const router = useRouter()

  let socket: WebSocket | null = null
  let attempt = 0
  let reconnectTimer: number | null = null
  let heartbeatTimer: number | null = null
  let stopped = false

  function wsUrl(): string {
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    return `${protocol}//${window.location.host}/ws`
  }

  function clearTimers(): void {
    if (reconnectTimer !== null) {
      window.clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
    if (heartbeatTimer !== null) {
      window.clearInterval(heartbeatTimer)
      heartbeatTimer = null
    }
  }

  function scheduleReconnect(): void {
    if (stopped) return
    const delay = RECONNECT_DELAYS[Math.min(attempt, RECONNECT_DELAYS.length - 1)]
    attempt += 1
    board.markConnection('reconnecting')
    reconnectTimer = window.setTimeout(() => connect(), delay)
  }

  function startHeartbeat(): void {
    if (heartbeatTimer !== null) return
    heartbeatTimer = window.setInterval(() => {
      if (socket?.readyState === WebSocket.OPEN) {
        socket.send(JSON.stringify({ type: 'PING' }))
      }
    }, HEARTBEAT_INTERVAL)
  }

  async function applyAndRefresh(): Promise<void> {
    await Promise.all([board.loadSnapshot(), board.refreshActivity()])
  }

  function handleMessage(event: MessageEvent<string>): void {
    let envelope: WsEnvelope
    try {
      envelope = JSON.parse(event.data) as WsEnvelope
    } catch {
      return
    }
    if (envelope.type === 'AUTH_OK') {
      const payload = envelope.payload as
        | { boardSeq?: number; onlineCount?: number; members?: PresenceMember[]; role?: string }
        | undefined
      board.markConnection('connected')
      attempt = 0
      board.boardSeq = Math.max(board.boardSeq, payload?.boardSeq ?? 0)
      board.onlineCount = payload?.onlineCount ?? 0
      if (Array.isArray(payload?.members)) {
        board.setPresence(payload.members, payload.onlineCount ?? payload.members.length)
      }
      startHeartbeat()
      void applyAndRefresh()
      return
    }
    if (envelope.type === 'PRESENCE') {
      const payload = envelope.payload as { onlineCount?: number; members?: PresenceMember[] } | undefined
      if (payload?.members) {
        board.setPresence(payload.members, payload.onlineCount ?? payload.members.length)
      }
      return
    }
    if (envelope.type === 'PONG') {
      board.lastMessageAt = Date.now()
      return
    }
    if (envelope.type === 'RESYNC_REQUIRED') {
      board.markConnection('reconnecting')
      void applyAndRefresh()
      socket?.close()
      return
    }
    const result = board.applyEnvelope(envelope)
    if (result === 'gap') {
      void board.loadSnapshot()
    } else if (result === 'applied') {
      void board.refreshActivity()
    }
  }

  function connect(): void {
    if (stopped || !auth.token) return
    clearTimers()
    board.markConnection('connecting')
    const ws = new WebSocket(wsUrl())
    socket = ws
    ws.onopen = () => {
      ws.send(JSON.stringify({ type: 'AUTH', token: auth.token }))
    }
    ws.onmessage = handleMessage
    ws.onclose = (event) => {
      clearTimers()
      if (event.code === 4401) {
        auth.clearLocal()
        stopped = true
        void router.replace({ name: 'login' })
        return
      }
      if (!stopped) {
        scheduleReconnect()
      }
    }
    ws.onerror = () => {
      ws.close()
    }
  }

  function start(): void {
    if (socket && (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING)) {
      return
    }
    stopped = false
    attempt = 0
    connect()
  }

  function stop(): void {
    stopped = true
    clearTimers()
    socket?.close()
    socket = null
    board.markConnection('offline')
  }

  onBeforeUnmount(stop)

  return { start, stop }
}