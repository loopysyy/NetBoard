<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { api } from '../../api/client'
import type { AuditItem } from '../../types'
import { roleLabel } from '../../types'

const items = ref<AuditItem[]>([])
const loading = ref(true)
const typeFilter = ref('')
const keyword = ref('')

onMounted(load)

async function load(): Promise<void> {
  loading.value = true
  try {
    const response = await api.admin.audit(200)
    items.value = response.items
  } catch {
    ElMessage.error('无法加载审计日志')
  } finally {
    loading.value = false
  }
}

const filtered = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return items.value.filter((item) => {
    if (typeFilter.value && item.type !== typeFilter.value) return false
    if (!query) return true
    return [item.actor, item.taskTitle ?? '', String(item.boardSeq)].join(' ').toLowerCase().includes(query)
  })
})

function typeLabel(type: string): string {
  if (type === 'TASK_CREATED') return '创建任务'
  if (type === 'TASK_UPDATED') return '更新任务'
  if (type === 'TASK_DELETED') return '删除任务'
  return type
}

function formatDateTime(value: string): string {
  const date = new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')} ${String(
    date.getHours()
  ).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}
</script>

<template>
  <div class="admin-page">
    <header class="admin-page__head">
      <div>
        <h1>审计日志</h1>
        <p>所有任务写操作都会记录操作者、角色与序号，用于追溯协作过程。</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <section class="nb-card filter-bar">
      <el-select v-model="typeFilter" clearable placeholder="全部操作">
        <el-option label="创建任务" value="TASK_CREATED" />
        <el-option label="更新任务" value="TASK_UPDATED" />
        <el-option label="删除任务" value="TASK_DELETED" />
      </el-select>
      <el-input v-model="keyword" placeholder="搜索操作者或任务标题" clearable />
      <span class="filter-count">共 {{ filtered.length }} 条</span>
    </section>

    <section class="nb-card table-card">
      <table class="audit-table">
        <thead>
          <tr>
            <th>序号</th>
            <th>操作</th>
            <th>任务</th>
            <th>操作者</th>
            <th>角色</th>
            <th>时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td class="muted">#{{ item.boardSeq }}</td>
            <td><span class="nb-pill" :class="`tone-${item.type === 'TASK_DELETED' ? 'high' : item.type === 'TASK_CREATED' ? 'low' : 'medium'}`">{{ typeLabel(item.type) }}</span></td>
            <td>{{ item.taskTitle || '—' }}</td>
            <td>{{ item.actor }}</td>
            <td class="muted">{{ item.actorRole ? roleLabel(item.actorRole) : '—' }}</td>
            <td class="muted">{{ formatDateTime(item.createdAt) }}</td>
          </tr>
          <tr v-if="!filtered.length">
            <td colspan="6" class="empty-row">暂无审计记录</td>
          </tr>
        </tbody>
      </table>
    </section>
  </div>
</template>

<style scoped>
.filter-bar {
  margin-top: 18px;
  padding: 12px 14px;
  display: flex;
  gap: 10px;
  align-items: center;
}

.filter-bar .el-input {
  max-width: 300px;
}

.filter-count {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--nb-text-3);
}

.table-card {
  margin-top: 12px;
  padding: 4px 18px 8px;
  overflow-x: auto;
}

.audit-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.audit-table th {
  text-align: left;
  font-size: 11px;
  font-weight: 600;
  color: var(--nb-text-3);
  padding: 12px 10px;
  border-bottom: 1px solid var(--nb-border);
}

.audit-table td {
  padding: 11px 10px;
  border-bottom: 1px solid var(--nb-border);
}

.audit-table tr:last-child td {
  border-bottom: none;
}

.muted {
  color: var(--nb-text-3);
  font-size: 11.5px;
}

.empty-row {
  text-align: center;
  padding: 36px 0 !important;
  color: var(--nb-text-3);
}
</style>