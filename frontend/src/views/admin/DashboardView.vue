<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { api } from '../../api/client'
import type { AdminOverview } from '../../types'
import { STATUS_LIST } from '../../types'

const router = useRouter()
const overview = ref<AdminOverview | null>(null)
const loading = ref(true)

onMounted(load)

async function load(): Promise<void> {
  loading.value = true
  try {
    overview.value = await api.admin.overview()
  } catch {
    ElMessage.error('无法加载运营数据')
  } finally {
    loading.value = false
  }
}

const statusRows = computed(() => {
  const counts = overview.value?.tasksByStatus ?? { TODO: 0, DOING: 0, REVIEW: 0, DONE: 0 }
  const total = Math.max(1, overview.value?.tasksTotal ?? 1)
  return STATUS_LIST.map((meta) => ({
    ...meta,
    count: counts[meta.value] ?? 0,
    percent: Math.round(((counts[meta.value] ?? 0) / total) * 100)
  }))
})

function formatDateTime(value: string): string {
  const date = new Date(value)
  return `${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')} ${String(
    date.getHours()
  ).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

function auditLabel(type: string): string {
  if (type === 'TASK_CREATED') return '创建任务'
  if (type === 'TASK_UPDATED') return '更新任务'
  if (type === 'TASK_DELETED') return '删除任务'
  return type
}
</script>

<template>
  <div class="admin-page">
    <header class="admin-page__head">
      <div>
        <h1>运营概览</h1>
        <p>账号审批、任务分布与系统实时状态。</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <section v-if="overview" class="metric-grid">
      <article class="metric nb-card">
        <span>注册用户</span>
        <b>{{ overview.usersTotal }}</b>
        <small>活跃成员 {{ overview.membersActive }}</small>
      </article>
      <article class="metric nb-card metric--warn" @click="router.push({ name: 'admin-approvals' })">
        <span>待审核账号</span>
        <b>{{ overview.pendingUsers }}</b>
        <small>点击进入审核队列</small>
      </article>
      <article class="metric nb-card">
        <span>任务总数</span>
        <b>{{ overview.tasksTotal }}</b>
        <small>逾期 {{ overview.overdueTasks }} 条</small>
      </article>
      <article class="metric nb-card">
        <span>在线会话</span>
        <b>{{ overview.onlineSessions }}</b>
        <small>boardSeq {{ overview.boardSeq }}</small>
      </article>
    </section>

    <div v-if="overview" class="admin-grid">
      <section class="nb-card panel">
        <header class="panel__head"><h2>任务状态分布</h2></header>
        <div class="status-dist">
          <div v-for="row in statusRows" :key="row.value" class="dist-row">
            <span class="dist-label">{{ row.label }}</span>
            <span class="dist-track"><i :class="`tone-${row.tone}`" :style="{ width: `${row.percent}%` }" /></span>
            <b>{{ row.count }}</b>
          </div>
        </div>
        <button type="button" class="panel__link" @click="router.push({ name: 'admin-tasks' })">查看任务总览 →</button>
      </section>

      <section class="nb-card panel">
        <header class="panel__head">
          <h2>最近审计</h2>
          <button type="button" class="panel__more" @click="router.push({ name: 'admin-audit' })">全部</button>
        </header>
        <ul class="audit">
          <li v-for="item in overview.recentAudit.slice(0, 6)" :key="item.id">
            <i />
            <div>
              <p><b>{{ item.actor }}</b> {{ auditLabel(item.type) }}<em>{{ item.taskTitle }}</em></p>
              <small>{{ formatDateTime(item.createdAt) }} · #{{ item.boardSeq }}</small>
            </div>
          </li>
          <li v-if="!overview.recentAudit.length" class="panel__empty">暂无审计记录</li>
        </ul>
      </section>
    </div>
  </div>
</template>

<style scoped>
.metric-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-top: 18px;
}

.metric {
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.metric span {
  font-size: 11.5px;
  color: var(--nb-text-3);
}

.metric b {
  font-size: 26px;
  letter-spacing: -0.03em;
}

.metric small {
  font-size: 11px;
  color: var(--nb-text-3);
}

.metric--warn {
  cursor: pointer;
  border-color: #fcd34d;
  background: #fffbeb;
}

html.dark .metric--warn {
  background: #2a2113;
  border-color: #78350f;
}

.metric--warn b {
  color: #b45309;
}

.admin-grid {
  margin-top: 14px;
  display: grid;
  grid-template-columns: 1.1fr 1fr;
  gap: 12px;
  align-items: start;
}

.panel {
  padding: 18px 20px;
}

.panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.panel__head h2 {
  font-size: 13.5px;
  font-weight: 700;
}

.panel__more {
  border: none;
  background: transparent;
  color: var(--nb-brand);
  font-size: 11.5px;
  cursor: pointer;
}

.panel__link {
  margin-top: 16px;
  border: none;
  background: transparent;
  color: var(--nb-brand);
  font-size: 11.5px;
  cursor: pointer;
  padding: 0;
}

.status-dist {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.dist-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.dist-label {
  width: 52px;
  font-size: 11.5px;
  color: var(--nb-text-2);
}

.dist-track {
  flex: 1;
  height: 8px;
  border-radius: 99px;
  background: var(--nb-surface-2);
  overflow: hidden;
}

.dist-track i {
  display: block;
  height: 100%;
  border-radius: 99px;
}

.dist-track i.tone-todo {
  background: #6366f1;
}

.dist-track i.tone-doing {
  background: #0ea5e9;
}

.dist-track i.tone-review {
  background: #f59e0b;
}

.dist-track i.tone-done {
  background: #10b981;
}

.dist-row b {
  width: 22px;
  text-align: right;
  font-size: 12px;
}

.audit {
  display: flex;
  flex-direction: column;
  gap: 11px;
}

.audit li {
  display: flex;
  gap: 9px;
  align-items: flex-start;
}

.audit li > i {
  width: 7px;
  height: 7px;
  border-radius: 99px;
  background: var(--nb-brand);
  margin-top: 5px;
  flex: none;
}

.audit p {
  font-size: 11.5px;
  line-height: 1.55;
  color: var(--nb-text-2);
}

.audit em {
  font-style: normal;
  font-weight: 600;
  color: var(--nb-text);
}

.audit small {
  font-size: 10.5px;
  color: var(--nb-text-3);
}

.panel__empty {
  font-size: 11.5px;
  color: var(--nb-text-3);
}

@media (max-width: 1200px) {
  .metric-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .admin-grid {
    grid-template-columns: 1fr;
  }
}
</style>