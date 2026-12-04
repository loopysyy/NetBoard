import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useBoardStore } from './board'
import type { Task, WsEnvelope } from '../types'

function makeTask(overrides: Partial<Task> = {}): Task {
  return {
    id: 'task-1',
    title: '测试任务',
    description: null,
    status: 'TODO',
    priority: 'MEDIUM',
    assignee: '张明',
    assigneeUserId: 'user-1',
    dueDate: null,
    progress: 0,
    tags: [],
    commentCount: 0,
    version: 1,
    createdAt: '2025-01-01T00:00:00Z',
    updatedAt: '2025-01-01T00:00:00Z',
    updatedBy: '张明',
    ...overrides
  }
}

function envelope(type: string, boardSeq: number, payload: unknown): WsEnvelope {
  return { type, boardSeq, eventId: `evt-${boardSeq}`, sentAt: new Date().toISOString(), payload }
}

describe('board store sequence handling', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
  })

  it('applies the next contiguous creation event', () => {
    const board = useBoardStore()
    board.boardSeq = 1

    const result = board.applyEnvelope(
      envelope('TASK_CREATED', 2, { task: makeTask({ id: 'new-task' }) })
    )

    expect(result).toBe('applied')
    expect(board.boardSeq).toBe(2)
    expect(board.byId.get('new-task')?.title).toBe('测试任务')
  })

  it('ignores duplicate and stale sequence numbers', () => {
    const board = useBoardStore()
    board.boardSeq = 5

    expect(board.applyEnvelope(envelope('TASK_CREATED', 5, { task: makeTask() }))).toBe('ignored')
    expect(board.applyEnvelope(envelope('TASK_CREATED', 3, { task: makeTask() }))).toBe('ignored')
    expect(board.boardSeq).toBe(5)
    expect(board.tasks).toHaveLength(0)
  })

  it('reports a gap without mutating local state', () => {
    const board = useBoardStore()
    board.boardSeq = 2

    const result = board.applyEnvelope(envelope('TASK_UPDATED', 4, { task: makeTask() }))

    expect(result).toBe('gap')
    expect(board.boardSeq).toBe(2)
    expect(board.tasks).toHaveLength(0)
  })

  it('removes a task on a contiguous deletion event', () => {
    const board = useBoardStore()
    board.boardSeq = 1
    board.upsert(makeTask({ id: 'to-delete' }))

    const result = board.applyEnvelope(envelope('TASK_DELETED', 2, { taskId: 'to-delete' }))

    expect(result).toBe('applied')
    expect(board.boardSeq).toBe(2)
    expect(board.byId.has('to-delete')).toBe(false)
  })

  it('never treats presence or handshake messages as sequence events', () => {
    const board = useBoardStore()
    board.boardSeq = 10

    expect(board.applyEnvelope(envelope('PRESENCE', 11, { onlineCount: 3, members: [] }))).toBe('ignored')
    expect(board.applyEnvelope(envelope('AUTH_OK', 11, { boardSeq: 99 }))).toBe('ignored')
    expect(board.applyEnvelope(envelope('PONG', 11, {}))).toBe('ignored')
    expect(board.boardSeq).toBe(10)
  })

  it('replaces a task in place on updates and sorts by priority then recency', () => {
    const board = useBoardStore()
    board.boardSeq = 1
    board.upsert(makeTask({ id: 'a', priority: 'LOW' }))
    board.upsert(makeTask({ id: 'b', priority: 'HIGH' }))

    board.applyEnvelope(
      envelope('TASK_UPDATED', 2, {
        task: makeTask({ id: 'a', priority: 'HIGH', updatedAt: '2025-01-02T00:00:00Z' })
      })
    )

    expect(board.tasks).toHaveLength(2)
    expect(board.byStatus.TODO[0].id).toBe('a')
    expect(board.byStatus.TODO[0].priority).toBe('HIGH')
  })

  it('filters tasks assigned to the current user', () => {
    const board = useBoardStore()
    board.upsert(makeTask({ id: 'mine', assigneeUserId: 'user-1' }))
    board.upsert(makeTask({ id: 'other', assigneeUserId: 'user-2' }))

    expect(board.myTasks('user-1').map((task) => task.id)).toEqual(['mine'])
    expect(board.myTasks(null)).toEqual([])
  })
})