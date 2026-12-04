<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Filter, Plus, Refresh, Search, Setting, UserFilled } from '@element-plus/icons-vue'
import AppHeader from '../components/AppHeader.vue'
import KanbanColumn from '../components/KanbanColumn.vue'
import TaskDialog from '../components/TaskDialog.vue'
import TaskDetailDrawer from '../components/TaskDetailDrawer.vue'
import UserAvatar from '../components/UserAvatar.vue'
import { api, ApiError } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { useBoardStore } from '../stores/board'
import type { Priority, Task, TaskStatus } from '../types'
import { PRIORITY_OPTIONS, STATUS_LIST, roleLabel } from '../types'

const auth = useAuthStore()
const board = useBoardStore()
const router = useRouter()

const view = ref<'all' | 'mine'>('all')
const keyword = ref('')
const priorityFilter = ref<Priority | ''>('')
const assigneeFilter = ref('')
const showFilter = ref(false)

const selected = ref<Task | null>(null)
const selectedTask = computed(() => (selected.value ? board.byId.get(selected.value.id) ?? selected.value : null))
const dialogOpen = ref(false)
const editing = ref<Task | null>(null)
const creatingStatus = ref<TaskStatus>('TODO')
const refreshing = ref(false)

onMounted(async () => {
  try {
    await board.loadSnapshot()
    await board.refreshActivity()
  } catch {
    ElMessage.error('无法加载任务数据，请检查网络或重新登录')
  }
})

const scopedTasks = computed(() => {
  let list = view.value === 'mine' ? board.myTasks(auth.user?.id ?? null) : board.tasks
  const query = keyword.value.trim().toLowerCase()
  if (query) {
    list = list.filter((task) => {
      const haystack = [task.title, task.description ?? '', task.assignee ?? '', ...task.tags].join(' ').toLowerCase()
      return haystack.includes(query)
    })
  }
  if (priorityFilter.value) list = list.filter((task) => task.priority === priorityFilter.value)
  if (assigneeFilter.value) list = list.filter((task) => (task.assignee ?? '') === assigneeFilter.value)
  return list
})

const columns = computed(() =>
  STATUS_LIST.map((meta) => ({
    meta,
    tasks: scopedTasks.value.filter((task) => task.status === meta.value)
  }))
)

const assigneeOptions = computed(() => {
  const names = new Set<string>()
  board.tasks.forEach((task) => {
    if (task.assignee) names.add(task.assignee)
  })
  return Array.from(names).sort()
})

const stats = computed(() => ({
  total: scopedTasks.value.length,
  todo: scopedTasks.value.filter((t) => t.status === 'TODO').length,
  doing: scopedTasks.value.filter((t) => t.status === 'DOING').length,
  review: scopedTasks.value.filter((t) => t.status === 'REVIEW').length,
  done: scopedTasks.value.filter((t) => t.status === 'DONE').length,
  claimable: scopedTasks.value.filter((t) => t.status === 'TODO' && !t.assigneeUserId).length,
  overdue: board.overdueCount
}))

const myOpen = computed(() => board.myTasks(auth.user?.id ?? null).filter((task) => task.status !== 'DONE').length)
const canDrag = computed(() => auth.isAdmin)

function relative(value: string): string {
  const diff = Date.now() - new Date(value).getTime()
  const minutes = Math.floor(diff / 60000)
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes} 分钟前`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} 小时前`
  return `${Math.floor(hours / 24)} 天前`
}

function activityLabel(type: string): string {
  if (type === 'TASK_CREATED') return '创建了任务'
  if (type === 'TASK_UPDATED') return '更新了任务'
  if (type === 'TASK_DELETED') return '删除了任务'
  if (type === 'TASK_CLAIMED') return '认领了任务'
  if (type === 'TASK_SUBMITTED') return '提交审核'
  if (type === 'TASK_APPROVED') return '通过了任务'
  if (type === 'TASK_REJECTED') return '打回了任务'
  return '操作了任务'
}

function taskTitle(taskId: string | null): string {
  if (!taskId) return ''
  return board.byId.get(taskId)?.title ?? '（已删除任务）'
}

function canMove(task: Task): boolean {
  return auth.isAdmin || (!!auth.user && task.assigneeUserId === auth.user.id)
}

function applyMutation(task: Task, boardSeq: number): void {
  board.upsert(task)
  board.boardSeq = Math.max(board.boardSeq, boardSeq)
}

function workflowError(caught: unknown, fallback: string): void {
  if (!(caught instanceof ApiError)) {
    ElMessage.error(fallback)
    return
  }
  if (caught.code === 'VERSION_CONFLICT' || caught.code === 'TASK_STATE_INVALID') {
    const current = caught.details.currentTask as Task | undefined
    if (current) board.upsert(current)
    ElMessage.warning(caught.code === 'TASK_STATE_INVALID' ? caught.message : '任务已被他人更新，已同步最新状态')
    return
  }
  ElMessage.error(caught.message || fallback)
}

async function claimTask(task: Task): Promise<void> {
  try {
    const response = await api.tasks.claim(task.id, task.version)
    applyMutation(response.task, response.boardSeq)
    ElMessage.success('认领成功，任务已进入「进行中」')
  } catch (caught) {
    workflowError(caught, '认领失败')
  }
}

async function submitTask(task: Task): Promise<void> {
  if (task.progress < 100) {
    ElMessage.warning('请先把进度更新到 100%，再提交管理员审核')
    return
  }
  try {
    const response = await api.tasks.submit(task.id, task.version)
    applyMutation(response.task, response.boardSeq)
    ElMessage.success('已提交审核，等待管理员确认')
  } catch (caught) {
    workflowError(caught, '提交审核失败')
  }
}

async function approveTask(task: Task): Promise<void> {
  try {
    const response = await api.tasks.review(task.id, task.version, true)
    applyMutation(response.task, response.boardSeq)
    ElMessage.success('审核通过，任务已放入「已完成」')
  } catch (caught) {
    workflowError(caught, '审核失败')
  }
}

async function rejectTask(task: Task): Promise<void> {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('填写打回原因，成员会在任务评论中看到。', '打回任务', {
      confirmButtonText: '确认打回',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputPlaceholder: '例如：缺少部署步骤说明，请补充后重新提交',
      inputValidator: (value: string) => (value && value.trim().length > 500 ? '原因不能超过 500 字' : true)
    })
    reason = result.value?.trim() ?? ''
  } catch {
    return
  }
  try {
    const response = await api.tasks.review(task.id, task.version, false, reason)
    applyMutation(response.task, response.boardSeq)
    ElMessage.success('已打回，任务回到「进行中」')
  } catch (caught) {
    workflowError(caught, '打回失败')
  }
}

async function handleDrop(taskId: string, status: TaskStatus): Promise<void> {
  const task = board.byId.get(taskId)
  if (!task || task.status === status) return
  if (!canMove(task)) {
    ElMessage.warning('只能调整指派给自己的任务')
    return
  }
  try {
    const response = await api.tasks.update(task.id, task.version, { status })
    board.upsert(response.task)
    board.boardSeq = Math.max(board.boardSeq, response.boardSeq)
    ElMessage.success(`已移动到「${STATUS_LIST.find((s) => s.value === status)?.label}」`)
  } catch (caught) {
    if (caught instanceof ApiError && caught.code === 'VERSION_CONFLICT') {
      const current = caught.details.currentTask as Task | undefined
      if (current) board.upsert(current)
      ElMessage.warning('任务已被他人更新，已同步最新状态，请重试')
      return
    }
    ElMessage.error(caught instanceof ApiError ? caught.message : '移动失败')
  }
}

function openCreate(status: TaskStatus = 'TODO'): void {
  if (!auth.isAdmin) return
  editing.value = null
  creatingStatus.value = status
  dialogOpen.value = true
}

function openEdit(task: Task): void {
  editing.value = task
  selected.value = null
  dialogOpen.value = true
}

function onSaved(task: Task, created: boolean): void {
  selected.value = task
  if (created) ElMessage.success('任务已创建')
}

function onRemoved(taskId: string): void {
  if (selected.value?.id === taskId) selected.value = null
}

async function refresh(): Promise<void> {
  refreshing.value = true
  try {
    await board.loadSnapshot()
    await board.refreshActivity()
    ElMessage.success('已刷新')
  } finally {
    refreshing.value = false
  }
}
</script>

<template>
  <div class="board-shell">
    <AppHeader />

    <div class="board-layout">
      <aside class="board-rail">
        <div class="board-rail__group">
          <p class="board-rail__label">工作区</p>
          <button type="button" class="board-rail__item" :class="{ active: view === 'all' }" @click="view = 'all'">
            <span class="rail-icon">▦</span> 全部任务
            <b>{{ board.tasks.length }}</b>
          </button>
          <button type="button" class="board-rail__item" :class="{ active: view === 'mine' }" @click="view = 'mine'">
            <span class="rail-icon">◉</span> 我的任务
            <b>{{ myOpen }}</b>
          </button>
        </div>

        <div class="board-rail__group">
          <p class="board-rail__label">账户</p>
          <button type="button" class="board-rail__item" @click="router.push({ name: 'profile' })">
            <span class="rail-icon">☺</span> 个人资料
          </button>
          <button v-if="auth.isAdmin" type="button" class="board-rail__item" @click="router.push({ name: 'admin-overview' })">
            <span class="rail-icon">⚙</span> 管理后台
          </button>
        </div>

        <div class="board-rail__card">
          <UserAvatar :name="auth.user?.nickname ?? 'U'" size="md" />
          <div>
            <b>{{ auth.user?.nickname }}</b>
            <p>{{ auth.user ? roleLabel(auth.user.role) : '' }} · {{ board.onlineCount }} 人在线</p>
          </div>
        </div>
      </aside>

      <main class="board-main">
        <header class="board-head">
          <div>
            <h1>{{ view === 'mine' ? '我的任务' : '协作任务看板' }}</h1>
            <p>
              {{ auth.isAdmin ? '管理员可编排全部任务，成员仅推进自己负责的任务。' : '查看团队任务，推进分配给自己的工作。' }}
            </p>
          </div>
          <div class="board-head__actions">
            <el-input
              v-model="keyword"
              class="board-search"
              placeholder="搜索标题、标签或负责人"
              :prefix-icon="Search"
              clearable
            />
            <el-popover v-model:visible="showFilter" placement="bottom-end" :width="260" trigger="click">
              <template #reference>
                <el-button :icon="Filter">筛选</el-button>
              </template>
              <div class="filter-panel">
                <label>优先级</label>
                <el-select v-model="priorityFilter" clearable placeholder="全部优先级" size="small">
                  <el-option v-for="option in PRIORITY_OPTIONS" :key="option.value" :label="option.label" :value="option.value" />
                </el-select>
                <label>负责人</label>
                <el-select v-model="assigneeFilter" clearable placeholder="全部负责人" size="small">
                  <el-option v-for="name in assigneeOptions" :key="name" :label="name" :value="name" />
                </el-select>
              </div>
            </el-popover>
            <el-button :icon="Refresh" :loading="refreshing" @click="refresh">刷新</el-button>
            <el-button v-if="auth.isAdmin" type="primary" :icon="Plus" @click="openCreate('TODO')">新建任务</el-button>
          </div>
        </header>

        <section class="board-stats">
          <div class="stat">
            <span>任务总数</span>
            <b>{{ stats.total }}</b>
          </div>
          <div class="stat tone-todo">
            <span>待处理</span>
            <b>{{ stats.todo }}</b>
          </div>
          <div class="stat tone-claim">
            <span>可认领</span>
            <b>{{ stats.claimable }}</b>
          </div>
          <div class="stat tone-doing">
            <span>进行中</span>
            <b>{{ stats.doing }}</b>
          </div>
          <div class="stat tone-review">
            <span>待审核</span>
            <b>{{ stats.review }}</b>
          </div>
          <div class="stat tone-done">
            <span>已完成</span>
            <b>{{ stats.done }}</b>
          </div>
          <div class="stat tone-danger">
            <span>已逾期</span>
            <b>{{ stats.overdue }}</b>
          </div>
        </section>

        <section class="kanban-grid">
          <KanbanColumn
            v-for="column in columns"
            :key="column.meta.value"
            :meta="column.meta"
            :tasks="column.tasks"
            :selected-id="selected?.id ?? null"
            :can-drag="canDrag"
            :can-add="auth.isAdmin"
            :is-admin="auth.isAdmin"
            :self-id="auth.user?.id ?? null"
            @select="selected = $event"
            @drop="handleDrop"
            @add="openCreate"
            @claim="claimTask"
            @submit="submitTask"
            @approve="approveTask"
            @reject="rejectTask"
          />
        </section>

        <section class="board-bottom">
          <article class="nb-card bottom-card">
            <header class="bottom-card__head">
              <h3><el-icon><UserFilled /></el-icon> 团队成员</h3>
              <span>{{ board.onlineCount }} 人在线</span>
            </header>
            <div class="member-list">
              <div v-for="member in board.members.slice(0, 5)" :key="member.nickname" class="member">
                <UserAvatar :name="member.nickname" size="md" />
                <b>{{ member.nickname }}</b>
                <small>{{ roleLabel(member.role) }}</small>
              </div>
              <div v-if="!board.members.length" class="bottom-card__empty">暂无其他在线成员</div>
            </div>
          </article>

          <article class="nb-card bottom-card">
            <header class="bottom-card__head">
              <h3>最近活动</h3>
              <span>{{ board.activity.length }} 条</span>
            </header>
            <ul class="activity">
              <li v-for="event in board.activity.slice(0, 4)" :key="event.id">
                <i class="activity__dot" :class="event.type.toLowerCase()" />
                <div>
                  <p><b>{{ event.actor }}</b> {{ activityLabel(event.type) }}<em>{{ taskTitle(event.taskId) }}</em></p>
                  <small>{{ relative(event.createdAt) }}</small>
                </div>
              </li>
              <li v-if="!board.activity.length" class="bottom-card__empty">暂无活动记录</li>
            </ul>
          </article>

          <article class="nb-card bottom-card">
            <header class="bottom-card__head">
              <h3>{{ auth.isAdmin ? '管理快捷入口' : '我的工作概览' }}</h3>
              <el-icon><Setting v-if="auth.isAdmin" /></el-icon>
            </header>
            <template v-if="auth.isAdmin">
              <p class="bottom-card__text">审核注册、分配任务、查看审计与系统配置。</p>
              <div class="quick-links">
                <button type="button" @click="router.push({ name: 'admin-approvals' })">待审核账号</button>
                <button type="button" @click="router.push({ name: 'admin-users' })">成员管理</button>
                <button type="button" @click="router.push({ name: 'admin-audit' })">审计日志</button>
              </div>
            </template>
            <template v-else>
              <div class="my-overview">
                <div><b>{{ myOpen }}</b><span>进行中的任务</span></div>
                <div><b>{{ board.myTasks(auth.user?.id ?? null).filter((t) => t.status === 'DONE').length }}</b><span>已完成任务</span></div>
                <div><b>{{ board.myTasks(auth.user?.id ?? null).filter((t) => t.dueDate && t.status !== 'DONE').length }}</b><span>有截止日期</span></div>
              </div>
              <p class="bottom-card__text">在「待处理」中认领任务，完成后提交管理员审核。</p>
            </template>
          </article>
        </section>
      </main>
    </div>

    <TaskDetailDrawer
      :task="selectedTask"
      @close="selected = null"
      @edit="openEdit"
      @removed="onRemoved"
    />
    <TaskDialog
      v-model="dialogOpen"
      :task="editing"
      :default-status="creatingStatus"
      @saved="onSaved"
    />
  </div>
</template>

<style scoped>
.board-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--nb-bg);
}

.board-layout {
  flex: 1;
  display: flex;
  min-height: 0;
}

.board-rail {
  width: 208px;
  flex: none;
  padding: 18px 14px;
  border-right: 1px solid var(--nb-border);
  background: var(--nb-surface);
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.board-rail__label {
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--nb-text-3);
  padding: 0 10px;
  margin-bottom: 6px;
}

.board-rail__item {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 8px 10px;
  border-radius: 9px;
  border: none;
  background: transparent;
  color: var(--nb-text-2);
  font-size: 12.5px;
  font-weight: 550;
  cursor: pointer;
  text-align: left;
}

.board-rail__item:hover {
  background: var(--nb-surface-2);
  color: var(--nb-text);
}

.board-rail__item.active {
  background: rgba(79, 70, 229, 0.09);
  color: var(--nb-brand);
  font-weight: 700;
}

.board-rail__item b {
  margin-left: auto;
  font-size: 11px;
  font-weight: 700;
  color: inherit;
  opacity: 0.7;
}

.rail-icon {
  width: 16px;
  text-align: center;
  font-size: 13px;
}

.board-rail__card {
  margin-top: auto;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px;
  border-radius: 12px;
  background: var(--nb-surface-2);
  border: 1px solid var(--nb-border);
}

.board-rail__card b {
  font-size: 12px;
  display: block;
}

.board-rail__card p {
  font-size: 10.5px;
  color: var(--nb-text-3);
  margin-top: 2px;
}

.board-main {
  flex: 1;
  min-width: 0;
  padding: 22px 26px 26px;
  overflow-y: auto;
}

.board-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.board-head h1 {
  font-size: 22px;
  letter-spacing: -0.025em;
}

.board-head p {
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--nb-text-3);
}

.board-head__actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.board-search {
  width: 230px;
}

.filter-panel {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.filter-panel label {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--nb-text-3);
}

.filter-panel label + label {
  margin-top: 4px;
}

.board-stats {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 10px;
  margin-top: 18px;
}

.stat {
  padding: 11px 14px;
  border-radius: 13px;
  background: var(--nb-surface);
  border: 1px solid var(--nb-border);
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.stat span {
  font-size: 11px;
  color: var(--nb-text-3);
}

.stat b {
  font-size: 19px;
  letter-spacing: -0.03em;
}

.stat.tone-todo b {
  color: #6366f1;
}

.stat.tone-claim b {
  color: #0d9488;
}

.stat.tone-doing b {
  color: #0ea5e9;
}

.stat.tone-review b {
  color: #d97706;
}

.stat.tone-done b {
  color: #059669;
}

.stat.tone-danger b {
  color: #dc2626;
}

.kanban-grid {
  margin-top: 16px;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  align-items: start;
}

.board-bottom {
  margin-top: 18px;
  display: grid;
  grid-template-columns: 1.15fr 1.2fr 1fr;
  gap: 12px;
}

.bottom-card {
  padding: 14px 16px;
}

.bottom-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.bottom-card__head h3 {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 700;
}

.bottom-card__head span {
  font-size: 11px;
  color: var(--nb-text-3);
}

.member-list {
  display: flex;
  gap: 14px;
  flex-wrap: wrap;
}

.member {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
}

.member b {
  font-size: 11px;
}

.member small {
  font-size: 10px;
  color: var(--nb-text-3);
}

.activity {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.activity li {
  display: flex;
  gap: 9px;
  align-items: flex-start;
}

.activity__dot {
  width: 7px;
  height: 7px;
  border-radius: 99px;
  margin-top: 5px;
  flex: none;
  background: var(--nb-brand);
}

.activity__dot.task_updated {
  background: #0ea5e9;
}

.activity__dot.task_deleted {
  background: #ef4444;
}

.activity__dot.task_created {
  background: #10b981;
}

.activity p {
  font-size: 11.5px;
  line-height: 1.55;
  color: var(--nb-text-2);
}

.activity em {
  font-style: normal;
  font-weight: 600;
  color: var(--nb-text);
}

.activity small {
  font-size: 10.5px;
  color: var(--nb-text-3);
}

.bottom-card__empty {
  font-size: 11.5px;
  color: var(--nb-text-3);
}

.bottom-card__text {
  font-size: 11.5px;
  line-height: 1.65;
  color: var(--nb-text-3);
}

.quick-links {
  margin-top: 10px;
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.quick-links button {
  padding: 6px 10px;
  border-radius: 8px;
  border: 1px solid var(--nb-border);
  background: var(--nb-surface-2);
  color: var(--nb-text-2);
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
}

.quick-links button:hover {
  border-color: var(--nb-brand);
  color: var(--nb-brand);
}

.my-overview {
  display: flex;
  gap: 18px;
}

.my-overview div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.my-overview b {
  font-size: 18px;
  letter-spacing: -0.02em;
}

.my-overview span {
  font-size: 10.5px;
  color: var(--nb-text-3);
}

@media (max-width: 1120px) {
  .board-stats {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .kanban-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .board-bottom {
    grid-template-columns: 1fr 1fr;
  }
}

@media (max-width: 900px) {
  .board-rail {
    display: none;
  }
}

@media (max-width: 760px) {
  .kanban-grid,
  .board-bottom {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>