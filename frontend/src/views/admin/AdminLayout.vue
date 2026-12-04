<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Document,
  Grid,
  List,
  Setting,
  UserFilled,
  User as UserIcon
} from '@element-plus/icons-vue'
import AppHeader from '../../components/AppHeader.vue'
import { api } from '../../api/client'

const route = useRoute()
const router = useRouter()
const pendingCount = ref(0)

async function refreshPending(): Promise<void> {
  try {
    const overview = await api.admin.overview()
    pendingCount.value = overview.pendingUsers
  } catch {
    pendingCount.value = 0
  }
}

onMounted(refreshPending)
watch(() => route.name, refreshPending)

const nav = [
  { name: 'admin-overview', label: '运营概览', icon: Grid },
  { name: 'admin-approvals', label: '注册审核', icon: UserIcon, badge: true },
  { name: 'admin-users', label: '成员管理', icon: UserFilled },
  { name: 'admin-tasks', label: '任务总览', icon: List },
  { name: 'admin-audit', label: '审计日志', icon: Document },
  { name: 'admin-settings', label: '系统设置', icon: Setting }
]

function active(name: string): boolean {
  return route.name === name
}
</script>

<template>
  <div class="admin-shell">
    <AppHeader />
    <div class="admin-layout">
      <aside class="admin-side">
        <div class="admin-side__title">
          <span>管理控制台</span>
          <small>仅管理员可见</small>
        </div>
        <nav class="admin-side__nav">
          <button
            v-for="item in nav"
            :key="item.name"
            type="button"
            class="admin-nav"
            :class="{ active: active(item.name) }"
            @click="router.push({ name: item.name })"
          >
            <el-icon :size="15"><component :is="item.icon" /></el-icon>
            <span>{{ item.label }}</span>
            <b v-if="item.badge && pendingCount" class="admin-nav__badge">{{ pendingCount }}</b>
          </button>
        </nav>
        <button type="button" class="admin-side__back" @click="router.push({ name: 'board' })">
          ← 返回任务看板
        </button>
      </aside>

      <main class="admin-main">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<style scoped>
.admin-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--nb-bg);
}

.admin-layout {
  flex: 1;
  display: flex;
  min-height: 0;
}

.admin-side {
  width: 218px;
  flex: none;
  padding: 20px 14px;
  background: var(--nb-surface);
  border-right: 1px solid var(--nb-border);
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.admin-side__title {
  padding: 0 10px;
}

.admin-side__title span {
  display: block;
  font-size: 13px;
  font-weight: 750;
  letter-spacing: -0.01em;
}

.admin-side__title small {
  font-size: 10.5px;
  color: var(--nb-text-3);
}

.admin-side__nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.admin-nav {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 8px 10px;
  border: none;
  border-radius: 9px;
  background: transparent;
  color: var(--nb-text-2);
  font-size: 12.5px;
  font-weight: 550;
  cursor: pointer;
  text-align: left;
}

.admin-nav:hover {
  background: var(--nb-surface-2);
  color: var(--nb-text);
}

.admin-nav.active {
  background: rgba(79, 70, 229, 0.09);
  color: var(--nb-brand);
  font-weight: 700;
}

.admin-nav span {
  flex: 1;
}

.admin-nav__badge {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 6px;
  background: var(--nb-danger);
  color: #fff;
  font-size: 10.5px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.admin-side__back {
  margin-top: auto;
  padding: 8px 10px;
  border-radius: 9px;
  border: 1px dashed var(--nb-border-strong);
  background: transparent;
  color: var(--nb-text-3);
  font-size: 11.5px;
  cursor: pointer;
}

.admin-side__back:hover {
  color: var(--nb-brand);
  border-color: var(--nb-brand);
}

.admin-main {
  flex: 1;
  min-width: 0;
  padding: 24px 28px 32px;
  overflow-y: auto;
}
</style>