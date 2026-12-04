import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { api, setTokenProvider } from '../api/client'
import type { RegisterPayload, User } from '../types'

const STORAGE_KEY = 'netboard.auth'

interface StoredAuth {
  token: string
  user: User
}

function readStored(): StoredAuth | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as StoredAuth) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(null)
  const user = ref<User | null>(null)
  const booting = ref(true)

  const isAuthenticated = computed(() => Boolean(token.value && user.value))
  const isAdmin = computed(() => user.value?.role === 'ADMIN')
  const isPending = computed(() => user.value?.status === 'PENDING')
  const displayName = computed(() => user.value?.nickname ?? '')
  const initials = computed(() => (user.value?.nickname ?? '?').slice(0, 1).toUpperCase())

  function persist(): void {
    if (token.value && user.value) {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify({ token: token.value, user: user.value }))
    } else {
      sessionStorage.removeItem(STORAGE_KEY)
    }
  }

  function setSession(nextToken: string, nextUser: User): void {
    token.value = nextToken
    user.value = nextUser
    persist()
  }

  async function login(username: string, password: string): Promise<User> {
    const response = await api.auth.login(username, password)
    setSession(response.token, response.user)
    return response.user
  }

  async function register(payload: RegisterPayload): Promise<User> {
    const response = await api.auth.register(payload)
    return response.user
  }

  async function logout(): Promise<void> {
    if (token.value) {
      try {
        await api.auth.logout()
      } catch {
        // Session may already be gone; local cleanup is what matters.
      }
    }
    token.value = null
    user.value = null
    persist()
  }

  function clearLocal(): void {
    token.value = null
    user.value = null
    persist()
  }

  async function restore(): Promise<void> {
    const stored = readStored()
    if (stored?.token) {
      token.value = stored.token
      user.value = stored.user
    }
    setTokenProvider(() => token.value)
    booting.value = false
    if (!token.value) {
      return
    }
    try {
      const fresh = await api.auth.me()
      user.value = fresh
      persist()
    } catch {
      clearLocal()
    }
  }

  async function refreshUser(): Promise<User> {
    const fresh = await api.auth.me()
    user.value = fresh
    persist()
    return fresh
  }

  async function updateProfile(changes: Partial<Pick<User, 'nickname' | 'email' | 'phone' | 'department' | 'bio'>>): Promise<User> {
    const updated = await api.profile.update(changes)
    user.value = updated
    persist()
    return updated
  }

  async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
    await api.profile.changePassword(currentPassword, newPassword)
  }

  return {
    token,
    user,
    booting,
    isAuthenticated,
    isAdmin,
    isPending,
    displayName,
    initials,
    login,
    register,
    logout,
    clearLocal,
    restore,
    refreshUser,
    updateProfile,
    changePassword
  }
})