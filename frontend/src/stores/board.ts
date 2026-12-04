import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { api } from '../api/client'
import type {
  ActivityItem,
  ConnectionStatus,
  PresenceMember,
  Task,
  TaskStatus,
  WsEnvelope
} from '../types'
import { PRIORITY_META } from '../types'

export type ApplyResult = 'applied' | 'ignored' | 'gap'

export const useBoardStore = defineStore('board', () => {
  const tasks = ref<Task[]>([])
  const boardSeq = ref(0)
  const loaded = ref(false)
  const loading = ref(false)
  const activity = ref<ActivityItem[]>([])
  const members = ref<PresenceMember[]>([])
  const onlineCount = ref(0)
  const connection = ref<ConnectionStatus>('idle')
  const lastSyncAt = ref<number | null>(null)
  const lastMessageAt = ref<number | null>(null)

  const byId = computed(() => {
    const map = new Map<string, Task>()
    tasks.value.forEach((task) => map.set(task.id, task))
    return map
  })

  const byStatus = computed(() => {
    const grouped: Record<TaskStatus, Task[]> = { TODO: [], DOING: [], REVIEW: [], DONE: [] }
    tasks.value.forEach((task) => {
      grouped[task.status]?.push(task)
    })
    ;(Object.keys(grouped) as TaskStatus[]).forEach((status) => {
      grouped[status].sort((a, b) => {
        const priority = PRIORITY_META[b.priority].weight - PRIORITY_META[a.priority].weight
        if (priority !== 0) return priority
        return new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime()
      })
    })
    return grouped
  })

  const activeCount = computed(() => tasks.value.filter((task) => task.status !== 'DONE').length)
  const doneCount = computed(() => tasks.value.filter((task) => task.status === 'DONE').length)
  const overdueCount = computed(() => {
    const today = new Date()
    today.setHours(0, 0, 0, 0)
    return tasks.value.filter((task) => {
      if (!task.dueDate || task.status === 'DONE') return false
      return new Date(`${task.dueDate}T00:00:00`).getTime() < today.getTime()
    }).length
  })

  function myTasks(userId: string | null): Task[] {
    if (!userId) return []
    return tasks.value.filter((task) => task.assigneeUserId === userId)
  }

  async function loadSnapshot(): Promise<void> {
    loading.value = true
    try {
      const response = await api.tasks.list()
      tasks.value = response.tasks
      boardSeq.value = Math.max(boardSeq.value, response.boardSeq)
      lastSyncAt.value = Date.now()
      loaded.value = true
    } finally {
      loading.value = false
    }
  }

  async function refreshActivity(): Promise<void> {
    try {
      const response = await api.activity()
      activity.value = response.events
    } catch {
      // Activity is a secondary panel; keep the board usable if it fails.
    }
  }

  function setPresence(nextMembers: PresenceMember[], count: number): void {
    members.value = nextMembers
    onlineCount.value = count
  }

  function markConnection(status: ConnectionStatus): void {
    connection.value = status
  }

  function upsert(task: Task): void {
    const index = tasks.value.findIndex((existing) => existing.id === task.id)
    if (index >= 0) {
      tasks.value.splice(index, 1, task)
    } else {
      tasks.value.push(task)
    }
  }

  function remove(taskId: string): void {
    tasks.value = tasks.value.filter((task) => task.id !== taskId)
  }

  function reset(): void {
    tasks.value = []
    boardSeq.value = 0
    loaded.value = false
    activity.value = []
    members.value = []
    onlineCount.value = 0
    connection.value = 'idle'
    lastSyncAt.value = null
    lastMessageAt.value = null
  }

  function applyEnvelope(envelope: WsEnvelope): ApplyResult {
    if (!envelope || typeof envelope.boardSeq !== 'number') return 'ignored'
    if (['PRESENCE', 'AUTH_OK', 'PONG'].includes(envelope.type)) return 'ignored'
    const seq = envelope.boardSeq
    if (seq <= 0 || seq <= boardSeq.value) return 'ignored'
    if (seq > boardSeq.value + 1) {
      return 'gap'
    }
    const payload = envelope.payload as { task?: Task; taskId?: string } | undefined
    if (envelope.type === 'TASK_CREATED' || envelope.type === 'TASK_UPDATED') {
      if (payload?.task) upsert(payload.task)
    } else if (envelope.type === 'TASK_DELETED') {
      const taskId = payload?.taskId
      if (taskId) remove(taskId)
    }
    boardSeq.value = seq
    lastMessageAt.value = Date.now()
    return 'applied'
  }

  return {
    tasks,
    boardSeq,
    loaded,
    loading,
    activity,
    members,
    onlineCount,
    connection,
    lastSyncAt,
    lastMessageAt,
    byId,
    byStatus,
    activeCount,
    doneCount,
    overdueCount,
    myTasks,
    loadSnapshot,
    refreshActivity,
    setPresence,
    markConnection,
    upsert,
    remove,
    reset,
    applyEnvelope
  }
})