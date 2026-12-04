export type Role = 'ADMIN' | 'MEMBER'
export type AccountStatus = 'PENDING' | 'ACTIVE' | 'DISABLED' | 'REJECTED'
export type TaskStatus = 'TODO' | 'DOING' | 'REVIEW' | 'DONE'
export type Priority = 'LOW' | 'MEDIUM' | 'HIGH'
export type ConnectionStatus = 'idle' | 'connecting' | 'connected' | 'reconnecting' | 'offline'

export interface User {
  id: string
  username: string
  nickname: string
  email: string | null
  phone: string | null
  department: string | null
  role: Role
  status: AccountStatus
  bio: string | null
  createdAt: string
  lastLoginAt: string | null
  approvedAt: string | null
}

export interface UserAdmin extends User {
  taskCount: number
  online: boolean
}

export interface Task {
  id: string
  title: string
  description: string | null
  status: TaskStatus
  priority: Priority
  assignee: string | null
  assigneeUserId: string | null
  dueDate: string | null
  progress: number
  tags: string[]
  commentCount: number
  version: number
  createdAt: string
  updatedAt: string
  updatedBy: string
}

export interface CommentItem {
  id: string
  taskId: string
  userId: string
  author: string
  content: string
  createdAt: string
}

export interface TaskListResponse {
  tasks: Task[]
  boardSeq: number
}

export interface TaskMutationResponse {
  task: Task
  boardSeq: number
}

export interface LoginResponse {
  token: string
  expiresInSeconds: number
  user: User
}

export interface RegisterPayload {
  username: string
  password: string
  nickname: string
  joinCode: string
  email?: string | null
  department?: string | null
}

export interface TaskCreatePayload {
  title: string
  description?: string | null
  status?: TaskStatus
  priority?: Priority
  assigneeUserId?: string | null
  dueDate?: string | null
  progress?: number
  tags?: string[]
}

export interface TaskChangesPayload {
  title?: string
  description?: string | null
  status?: TaskStatus
  priority?: Priority
  assigneeUserId?: string | null
  dueDate?: string | null
  progress?: number
  tags?: string[]
}

export interface AdminOverview {
  usersTotal: number
  membersActive: number
  pendingUsers: number
  tasksTotal: number
  tasksByStatus: Record<TaskStatus, number>
  overdueTasks: number
  boardSeq: number
  onlineSessions: number
  recentAudit: AuditItem[]
}

export interface AuditItem {
  id: number
  type: string
  taskId: string | null
  taskTitle: string | null
  actor: string
  actorRole: Role | null
  boardSeq: number
  createdAt: string
}

export interface AdminSettings {
  boardName: string
  joinCodeMasked: string
  maxTasks: number
  maxSessions: number
  maxWs: number
  maxComments: number
  allowedOrigins: string[]
  serverPort: number
  database: string
  version: string
}

export interface PresenceMember {
  nickname: string
  role: Role
  connectedAt: string
}

export interface PresenceResponse {
  onlineCount: number
  members: PresenceMember[]
  boardSeq: number
}

export interface ActivityItem {
  id: number
  type: string
  taskId: string | null
  actor: string
  boardSeq: number
  createdAt: string
}

export interface ActivityResponse {
  events: ActivityItem[]
}

export interface WsEnvelope {
  type: string
  boardSeq: number
  eventId: string
  sentAt: string
  payload: unknown
}

export interface ApiErrorBody {
  code: string
  message: string
  details?: Record<string, unknown>
}

export interface StatusMeta {
  value: TaskStatus
  label: string
  tone: 'todo' | 'doing' | 'review' | 'done'
  hint: string
}

export const STATUS_LIST: StatusMeta[] = [
  { value: 'TODO', label: '待处理', tone: 'todo', hint: '等待认领或排期' },
  { value: 'DOING', label: '进行中', tone: 'doing', hint: '正在推进' },
  { value: 'REVIEW', label: '待审核', tone: 'review', hint: '等待验收' },
  { value: 'DONE', label: '已完成', tone: 'done', hint: '交付完成' }
]

export const PRIORITY_META: Record<Priority, { label: string; tone: string; weight: number }> = {
  HIGH: { label: '高', tone: 'high', weight: 3 },
  MEDIUM: { label: '中', tone: 'medium', weight: 2 },
  LOW: { label: '低', tone: 'low', weight: 1 }
}

export const PRIORITY_OPTIONS = [
  { value: 'HIGH', label: '高优先级' },
  { value: 'MEDIUM', label: '中优先级' },
  { value: 'LOW', label: '低优先级' }
]

export const STATUS_OPTIONS = STATUS_LIST.map((s) => ({ value: s.value, label: s.label }))

export function statusMeta(status: TaskStatus): StatusMeta {
  return STATUS_LIST.find((s) => s.value === status) ?? STATUS_LIST[0]
}

export function roleLabel(role: Role): string {
  return role === 'ADMIN' ? '管理员' : '成员'
}

export function accountStatusMeta(status: AccountStatus): { label: string; tone: string } {
  switch (status) {
    case 'ACTIVE':
      return { label: '已启用', tone: 'active' }
    case 'PENDING':
      return { label: '待审核', tone: 'pending' }
    case 'REJECTED':
      return { label: '已拒绝', tone: 'rejected' }
    default:
      return { label: '已禁用', tone: 'disabled' }
  }
}