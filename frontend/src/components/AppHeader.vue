<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowDown, Bell, Setting, User } from '@element-plus/icons-vue'
import UserAvatar from './UserAvatar.vue'
import ThemeToggle from './ThemeToggle.vue'
import { useAuthStore } from '../stores/auth'
import { useBoardStore } from '../stores/board'
import { roleLabel } from '../types'

const auth = useAuthStore()
const board = useBoardStore()
const router = useRouter()

const now = ref(new Date())
let timer: number | undefined

onMounted(() => {
  timer = window.setInterval(() => (now.value = new Date()), 30000)
})

onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer)
})

const connection = computed(() => {
  switch (board.connection) {
    case 'connected':
      return { label: '实时同步中', tone: 'online' }
    case 'connecting':
      return { label: '正在连接', tone: 'pending' }
    case 'reconnecting':
      return { label: '正在重连', tone: 'pending' }
    default:
      return { label: '离线', tone: 'offline' }
  }
})

function signOut(): void {
  void auth.logout().then(() => router.replace({ name: 'login' }))
}
</script>

<template>
  <header class="app-header">
    <RouterLink :to="{ name: 'board' }" class="app-header__brand">
      <span class="brand-mark">N</span>
      <span class="brand-name">NetBoard</span>
      <span class="brand-sub">局域网协作任务看板</span>
    </RouterLink>

    <div class="app-header__spacer" />

    <span class="conn-pill" :class="`tone-${connection.tone}`">
      <i />
      {{ connection.label }}
    </span>

    <ThemeToggle />

    <el-dropdown trigger="click">
      <button type="button" class="app-header__bell" aria-label="通知">
        <el-icon :size="17"><Bell /></el-icon>
        <i class="app-header__dot" />
      </button>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item disabled>暂无新的系统通知</el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>

    <el-dropdown trigger="click">
      <button type="button" class="app-header__user">
        <UserAvatar :name="auth.user?.nickname ?? '访客'" size="sm" />
        <span class="app-header__user-meta">
          <b>{{ auth.user?.nickname }}</b>
          <small>{{ auth.user ? roleLabel(auth.user.role) : '' }}</small>
        </span>
        <el-icon :size="12"><ArrowDown /></el-icon>
      </button>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item :icon="User" @click="router.push({ name: 'profile' })">个人资料</el-dropdown-item>
          <el-dropdown-item v-if="auth.isAdmin" :icon="Setting" @click="router.push({ name: 'admin-overview' })">
            管理后台
          </el-dropdown-item>
          <el-dropdown-item divided @click="signOut">退出登录</el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
  </header>
</template>

<style scoped>
.app-header {
  display: flex;
  align-items: center;
  gap: 14px;
  height: 60px;
  padding: 0 24px;
  background: var(--nb-surface);
  border-bottom: 1px solid var(--nb-border);
  flex: none;
}

.app-header__brand {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  color: inherit;
  text-decoration: none;
}

.brand-mark {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(140deg, #6366f1, #4f46e5 60%, #4338ca);
  color: #fff;
  font-size: 16px;
  font-weight: 800;
  box-shadow: 0 4px 10px rgba(79, 70, 229, 0.3);
}

.brand-name {
  font-size: 16px;
  font-weight: 750;
  letter-spacing: -0.02em;
}

.brand-sub {
  font-size: 11.5px;
  color: var(--nb-text-3);
  border-left: 1px solid var(--nb-border);
  padding-left: 9px;
}

.app-header__spacer {
  flex: 1;
}

.conn-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 11px;
  border-radius: 99px;
  font-size: 11.5px;
  font-weight: 600;
  background: var(--nb-surface-2);
  color: var(--nb-text-2);
}

.conn-pill i {
  width: 6px;
  height: 6px;
  border-radius: 99px;
  background: currentColor;
}

.conn-pill.tone-online {
  background: #e8f8f0;
  color: #0f8a5f;
}

.conn-pill.tone-pending {
  background: #fef4e6;
  color: #b45309;
}

.conn-pill.tone-offline {
  background: #f1f5f9;
  color: #64748b;
}

.app-header__bell {
  position: relative;
  width: 34px;
  height: 34px;
  border: 1px solid var(--nb-border);
  border-radius: 10px;
  background: var(--nb-surface);
  color: var(--nb-text-2);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.app-header__bell:hover {
  border-color: var(--nb-border-strong);
}

.app-header__dot {
  position: absolute;
  top: 7px;
  right: 8px;
  width: 6px;
  height: 6px;
  border-radius: 99px;
  background: var(--nb-danger);
  border: 1px solid var(--nb-surface);
}

.app-header__user {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px 4px 4px;
  border-radius: 10px;
  border: 1px solid transparent;
  background: transparent;
  cursor: pointer;
  color: var(--nb-text);
}

.app-header__user:hover {
  background: var(--nb-surface-2);
}

.app-header__user-meta {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.2;
}

.app-header__user-meta b {
  font-size: 12.5px;
}

.app-header__user-meta small {
  font-size: 10.5px;
  color: var(--nb-text-3);
}
</style>