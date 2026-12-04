import type {
  ActivityResponse,
  AdminOverview,
  AdminSettings,
  AuditItem,
  CommentItem,
  LoginResponse,
  PresenceResponse,
  RegisterPayload,
  Task,
  TaskChangesPayload,
  TaskCreatePayload,
  TaskListResponse,
  TaskMutationResponse,
  User,
  UserAdmin
} from '../types'

const API_BASE = '/api'
let tokenProvider: () => string | null = () => null

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly details: Record<string, unknown>

  constructor(status: number, code: string, message: string, details: Record<string, unknown> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.details = details
  }
}

export function setTokenProvider(provider: () => string | null): void {
  tokenProvider = provider
}

interface RequestOptions {
  method?: string
  body?: unknown
  auth?: boolean
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  if (options.auth !== false) {
    const token = tokenProvider()
    if (token) {
      headers.Authorization = `Bearer ${token}`
    }
  }
  const response = await fetch(`${API_BASE}${path}`, {
    method: options.method ?? 'GET',
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body)
  })
  if (response.status === 401 && options.auth !== false) {
    window.dispatchEvent(new CustomEvent('netboard:unauthorized'))
  }
  if (response.status === 204) {
    return undefined as T
  }
  const text = await response.text()
  const data = text ? JSON.parse(text) : null
  if (!response.ok) {
    const body = (data ?? {}) as { code?: string; message?: string; details?: Record<string, unknown> }
    throw new ApiError(response.status, body.code ?? 'INTERNAL_ERROR', body.message ?? '请求失败', body.details ?? {})
  }
  return data as T
}

export const api = {
  health: () => request<{ status: string; database: string; boardSeq: number }>('/health', { auth: false }),

  auth: {
    register: (payload: RegisterPayload) =>
      request<{ user: User }>('/auth/register', { method: 'POST', body: payload, auth: false }),
    login: (username: string, password: string) =>
      request<LoginResponse>('/auth/login', { method: 'POST', body: { username, password }, auth: false }),
    logout: () => request<void>('/auth/logout', { method: 'POST' }),
    me: () => request<User>('/auth/me')
  },

  profile: {
    update: (changes: Partial<Pick<User, 'nickname' | 'email' | 'phone' | 'department' | 'bio'>>) =>
      request<User>('/profile', { method: 'PATCH', body: changes }),
    changePassword: (currentPassword: string, newPassword: string) =>
      request<void>('/profile/password', { method: 'POST', body: { currentPassword, newPassword } })
  },

  tasks: {
    list: () => request<TaskListResponse>('/tasks'),
    get: (id: string) => request<Task>(`/tasks/${id}`),
    create: (payload: TaskCreatePayload) => request<TaskMutationResponse>('/tasks', { method: 'POST', body: payload }),
    update: (id: string, expectedVersion: number, changes: TaskChangesPayload) =>
      request<TaskMutationResponse>(`/tasks/${id}`, {
        method: 'PATCH',
        body: { expectedVersion, changes }
      }),
    remove: (id: string, expectedVersion: number) =>
      request<void>(`/tasks/${id}?expectedVersion=${expectedVersion}`, { method: 'DELETE' }),
    claim: (id: string, expectedVersion: number) =>
      request<TaskMutationResponse>(`/tasks/${id}/claim?expectedVersion=${expectedVersion}`, { method: 'POST' }),
    submit: (id: string, expectedVersion: number) =>
      request<TaskMutationResponse>(`/tasks/${id}/submit?expectedVersion=${expectedVersion}`, { method: 'POST' }),
    review: (id: string, expectedVersion: number, approved: boolean, comment?: string) =>
      request<TaskMutationResponse>(`/tasks/${id}/review`, {
        method: 'POST',
        body: { expectedVersion, approved, comment: comment?.trim() || null }
      }),
    comments: (id: string) => request<{ items: CommentItem[] }>(`/tasks/${id}/comments`),
    addComment: (id: string, content: string) =>
      request<CommentItem>(`/tasks/${id}/comments`, { method: 'POST', body: { content } })
  },

  activity: () => request<ActivityResponse>('/activity'),
  presence: () => request<PresenceResponse>('/presence'),

  admin: {
    overview: () => request<AdminOverview>('/admin/overview'),
    users: (query: { status?: string; role?: string; q?: string } = {}) => {
      const params = new URLSearchParams()
      if (query.status) params.set('status', query.status)
      if (query.role) params.set('role', query.role)
      if (query.q) params.set('q', query.q)
      const suffix = params.toString()
      return request<{ items: UserAdmin[]; total: number }>(`/admin/users${suffix ? `?${suffix}` : ''}`)
    },
    approve: (id: string) => request<UserAdmin>(`/admin/users/${id}/approve`, { method: 'POST' }),
    reject: (id: string) => request<UserAdmin>(`/admin/users/${id}/reject`, { method: 'POST' }),
    updateUser: (id: string, changes: { status?: string; role?: string }) =>
      request<UserAdmin>(`/admin/users/${id}`, { method: 'PATCH', body: changes }),
    audit: (limit = 50) => request<{ items: AuditItem[] }>(`/admin/audit?limit=${limit}`),
    settings: () => request<AdminSettings>('/admin/settings')
  }
}