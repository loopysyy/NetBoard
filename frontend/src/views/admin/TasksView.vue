<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import TaskDialog from '../../components/TaskDialog.vue'
import { api, ApiError } from '../../api/client'
import { useBoardStore } from '../../stores/board'
import type { Task, TaskStatus } from '../../types'
import { PRIORITY_META, STATUS_LIST, statusMeta } from '../../types'

const board = useBoardStore()
const keyword = ref('')
const statusFilter = ref<TaskStatus | ''>('')
const loading = ref(true)
const dialogOpen = ref(false)
const editing = ref<Task | null>(null)

onMounted(async () => {
  loading.value = true
  try {
    await board.loadSnapshot()
  } catch {
    ElMessage.error('无法加载任务')
  } finally {
    loading.value = false
  }
})

const filtered = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return board.tasks.filter((task) => {
    if (statusFilter.value && task.status !== statusFilter.value) return false
    if (!query) return true
    return [task.title, task.description ?? '', task.assignee ?? ''].join(' ').toLowerCase().includes(query)
  })
})

function formatDate(value: string | null): string {
  if (!value) return '—'
  const date = new Date(`${value}T00:00:00`)
  return `${date.getMonth() + 1}月${date.getDate()}日`
}

function openCreate(): void {
  editing.value = null
  dialogOpen.value = true
}

function openEdit(task: Task): void {
  editing.value = task
  dialogOpen.value = true
}

async function remove(task: Task): Promise<void> {
  try {
    await ElMessageBox.confirm(`确定删除任务「${task.title}」吗？`, '删除任务', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await api.tasks.remove(task.id, task.version)
    board.remove(task.id)
    ElMessage.success('任务已删除')
  } catch (caught) {
    ElMessage.error(caught instanceof ApiError ? caught.message : '删除失败')
  }
}
</script>

<template>
  <div class="admin-page">
    <header class="admin-page__head">
      <div>
        <h1>任务总览</h1>
        <p>管理员可创建、编辑和删除任意任务，并指定负责人。</p>
      </div>
      <div class="head-actions">
        <el-button type="primary" :icon="Plus" @click="openCreate">新建任务</el-button>
      </div>
    </header>

    <section class="nb-card filter-bar">
      <el-input v-model="keyword" placeholder="搜索任务标题、描述或负责人" :prefix-icon="Search" clearable />
      <el-select v-model="statusFilter" clearable placeholder="全部状态">
        <el-option v-for="option in STATUS_LIST" :key="option.value" :label="option.label" :value="option.value" />
      </el-select>
      <el-button :icon="Refresh" :loading="loading" @click="board.loadSnapshot()">刷新</el-button>
    </section>

    <section class="nb-card table-card">
      <table class="task-table">
        <thead>
          <tr>
            <th>任务</th>
            <th>状态</th>
            <th>优先级</th>
            <th>负责人</th>
            <th>进度</th>
            <th>截止</th>
            <th class="right">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="task in filtered" :key="task.id">
            <td>
              <b class="task-title">{{ task.title }}</b>
              <small class="task-tags">{{ task.tags.join(' · ') || '无标签' }}</small>
            </td>
            <td><span class="nb-pill" :class="`tone-${statusMeta(task.status).tone}`">{{ statusMeta(task.status).label }}</span></td>
            <td>{{ PRIORITY_META[task.priority].label }}</td>
            <td>{{ task.assignee || '未指派' }}</td>
            <td>{{ task.progress }}%</td>
            <td class="muted">{{ formatDate(task.dueDate) }}</td>
            <td class="right">
              <el-button link @click="openEdit(task)">编辑</el-button>
              <el-button link type="danger" @click="remove(task)">删除</el-button>
            </td>
          </tr>
          <tr v-if="!filtered.length">
            <td colspan="7" class="empty-row">暂无任务</td>
          </tr>
        </tbody>
      </table>
    </section>

    <TaskDialog v-model="dialogOpen" :task="editing" @saved="dialogOpen = false" />
  </div>
</template>

<style scoped>
.head-actions {
  display: flex;
  gap: 8px;
}

.filter-bar {
  margin-top: 18px;
  padding: 12px 14px;
  display: flex;
  gap: 10px;
}

.filter-bar .el-input {
  max-width: 320px;
}

.table-card {
  margin-top: 12px;
  padding: 4px 18px 8px;
  overflow-x: auto;
}

.task-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.task-table th {
  text-align: left;
  font-size: 11px;
  font-weight: 600;
  color: var(--nb-text-3);
  padding: 12px 10px;
  border-bottom: 1px solid var(--nb-border);
  white-space: nowrap;
}

.task-table td {
  padding: 11px 10px;
  border-bottom: 1px solid var(--nb-border);
  vertical-align: middle;
}

.task-table tr:last-child td {
  border-bottom: none;
}

.task-title {
  display: block;
  font-size: 12.5px;
}

.task-tags {
  display: block;
  font-size: 10.5px;
  color: var(--nb-text-3);
  margin-top: 2px;
}

.muted {
  color: var(--nb-text-3);
  font-size: 11.5px;
}

.right {
  text-align: right;
}

.empty-row {
  text-align: center;
  padding: 36px 0 !important;
  color: var(--nb-text-3);
}
</style>