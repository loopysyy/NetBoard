<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, EditPen } from '@element-plus/icons-vue'
import UserAvatar from './UserAvatar.vue'
import { api, ApiError } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { useBoardStore } from '../stores/board'
import type { CommentItem, Task, TaskStatus } from '../types'
import { PRIORITY_META, STATUS_OPTIONS, statusMeta } from '../types'

const props = defineProps<{ task: Task | null }>()
const emit = defineEmits<{
  (e: 'close'): void
  (e: 'edit', task: Task): void
  (e: 'removed', taskId: string): void
}>()

const auth = useAuthStore()
const board = useBoardStore()

const comments = ref<CommentItem[]>([])
const commentsLoading = ref(false)
const commentDraft = ref('')
const posting = ref(false)

const status = ref<TaskStatus>('TODO')
const progress = ref(0)
const saving = ref(false)
const actionLoading = ref(false)

watch(
  () => props.task,
  (task) => {
    if (!task) return
    status.value = task.status
    progress.value = task.progress
    commentDraft.value = ''
    if (canComment.value) void loadComments(task.id)
  },
  { immediate: true }
)

const canEditAll = computed(() => auth.isAdmin)
const canUpdateProgress = computed(() => {
  if (!props.task) return false
  if (auth.isAdmin) return true
  return !!auth.user && props.task.assigneeUserId === auth.user.id && props.task.status === 'DOING'
})
const canComment = computed(() => {
  if (!props.task) return false
  return auth.isAdmin || (!!auth.user && props.task.assigneeUserId === auth.user.id)
})
const isOwn = computed(() => !!auth.user && !!props.task && props.task.assigneeUserId === auth.user.id)
const canClaim = computed(
  () => !auth.isAdmin && !!props.task && props.task.status === 'TODO' && !props.task.assigneeUserId
)
const canSubmit = computed(() => {
  const task = props.task
  if (!task || auth.isAdmin || !auth.user) return false
  return task.status === 'DOING' && task.assigneeUserId === auth.user.id
})
const canReview = computed(() => auth.isAdmin && props.task?.status === 'REVIEW')
const progressDirty = computed(() => {
  const task = props.task
  if (!task) return false
  return task.progress !== progress.value || (canEditAll.value && task.status !== status.value)
})

const statusInfo = computed(() => (props.task ? statusMeta(props.task.status) : null))
const priority = computed(() => (props.task ? PRIORITY_META[props.task.priority] : null))

function formatDate(value: string | null): string {
  if (!value) return '未设置'
  const date = new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function formatDateTime(value: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  return `${formatDate(value)} ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

function relative(value: string): string {
  const diff = Date.now() - new Date(value).getTime()
  const minutes = Math.floor(diff / 60000)
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes} 分钟前`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} 小时前`
  const days = Math.floor(hours / 24)
  return days < 30 ? `${days} 天前` : formatDate(value)
}

async function loadComments(taskId: string): Promise<void> {
  commentsLoading.value = true
  try {
    const response = await api.tasks.comments(taskId)
    if (props.task?.id === taskId) comments.value = response.items
  } catch {
    comments.value = []
  } finally {
    commentsLoading.value = false
  }
}

function handleError(caught: unknown, fallback: string): void {
  if (!(caught instanceof ApiError)) {
    ElMessage.error(fallback)
    return
  }
  if (caught.code === 'VERSION_CONFLICT' || caught.code === 'TASK_STATE_INVALID') {
    const current = caught.details.currentTask as Task | undefined
    if (current) {
      board.upsert(current)
      status.value = current.status
      progress.value = current.progress
      ElMessage.warning(
        caught.code === 'TASK_STATE_INVALID' ? caught.message : '该任务已被他人更新，已同步到最新版本，请重新确认'
      )
      return
    }
  }
  if (caught.code === 'FIELD_FORBIDDEN') {
    ElMessage.error('你没有修改这些字段的权限')
    return
  }
  if (caught.code === 'TASK_NOT_FOUND') {
    ElMessage.warning('任务已被删除')
    emit('close')
    return
  }
  ElMessage.error(caught.message || fallback)
}

async function saveQuick(): Promise<void> {
  const task = props.task
  if (!task || !progressDirty.value) return
  saving.value = true
  try {
    const changes: { status?: TaskStatus; progress: number } = { progress: progress.value }
    if (canEditAll.value) changes.status = status.value
    const response = await api.tasks.update(task.id, task.version, changes)
    applyMutation(response.task, response.boardSeq)
    ElMessage.success('已保存')
  } catch (caught) {
    handleError(caught, '保存失败')
  } finally {
    saving.value = false
  }
}

function applyMutation(task: Task, boardSeq: number): void {
  board.upsert(task)
  board.boardSeq = Math.max(board.boardSeq, boardSeq)
}

async function claimTask(): Promise<void> {
  const task = props.task
  if (!task) return
  actionLoading.value = true
  try {
    const response = await api.tasks.claim(task.id, task.version)
    applyMutation(response.task, response.boardSeq)
    ElMessage.success('认领成功，任务已进入「进行中」')
  } catch (caught) {
    handleError(caught, '认领失败')
  } finally {
    actionLoading.value = false
  }
}

async function submitForReview(): Promise<void> {
  const task = props.task
  if (!task) return
  if (progress.value < 100) {
    ElMessage.warning('请先把进度更新到 100%，再提交管理员审核')
    return
  }
  actionLoading.value = true
  try {
    const response = await api.tasks.submit(task.id, task.version)
    applyMutation(response.task, response.boardSeq)
    ElMessage.success('已提交审核，等待管理员确认')
  } catch (caught) {
    handleError(caught, '提交审核失败')
  } finally {
    actionLoading.value = false
  }
}

async function reviewTask(approved: boolean): Promise<void> {
  const task = props.task
  if (!task) return
  let reason = ''
  if (!approved) {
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
  }
  actionLoading.value = true
  try {
    const response = await api.tasks.review(task.id, task.version, approved, reason)
    applyMutation(response.task, response.boardSeq)
    ElMessage.success(approved ? '审核通过，任务已放入「已完成」' : '已打回，任务回到「进行中」')
  } catch (caught) {
    handleError(caught, approved ? '审核失败' : '打回失败')
  } finally {
    actionLoading.value = false
  }
}

async function submitComment(): Promise<void> {
  const task = props.task
  const content = commentDraft.value.trim()
  if (!task || !content) return
  posting.value = true
  try {
    const comment = await api.tasks.addComment(task.id, content)
    comments.value.push(comment)
    commentDraft.value = ''
    const next = { ...task, commentCount: task.commentCount + 1 }
    board.upsert(next)
  } catch (caught) {
    handleError(caught, '评论失败')
  } finally {
    posting.value = false
  }
}

async function removeTask(): Promise<void> {
  const task = props.task
  if (!task) return
  try {
    await ElMessageBox.confirm(`确定删除任务「${task.title}」吗？此操作不可撤销。`, '删除任务', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  actionLoading.value = true
  try {
    await api.tasks.remove(task.id, task.version)
    board.remove(task.id)
    ElMessage.success('任务已删除')
    emit('removed', task.id)
  } catch (caught) {
    handleError(caught, '删除失败')
  } finally {
    actionLoading.value = false
  }
}
</script>

<template>
  <el-drawer
    :model-value="!!task"
    size="480px"
    :with-header="false"
    class="nb-drawer"
    @close="emit('close')"
  >
    <div v-if="task" class="detail">
      <header class="detail__head">
        <div class="detail__badges">
          <span v-if="statusInfo" class="nb-pill" :class="`tone-${statusInfo.tone}`">{{ statusInfo.label }}</span>
          <span v-if="priority" class="nb-pill" :class="`tone-${priority.tone}`">{{ priority.label }}优先级</span>
          <span class="detail__id">#{{ task.id.slice(0, 8) }}</span>
        </div>
        <h2 class="detail__title">{{ task.title }}</h2>
        <p class="detail__sub">
          由 {{ task.updatedBy }} 更新于 {{ formatDateTime(task.updatedAt) }} · v{{ task.version }}
        </p>
      </header>

      <section class="detail__page">
        <div class="detail__quick">
          <div class="detail__quick-row">
            <label>状态</label>
            <el-select v-model="status" :disabled="!canEditAll" size="small" style="width: 130px">
              <el-option v-for="option in STATUS_OPTIONS" :key="option.value" :label="option.label" :value="option.value" />
            </el-select>
          </div>
          <div class="detail__quick-row">
            <label>进度</label>
            <el-slider
              v-model="progress"
              :disabled="!canUpdateProgress"
              :step="5"
              :show-tooltip="false"
              style="flex: 1"
            />
            <span class="detail__quick-value">{{ progress }}%</span>
          </div>
          <div v-if="!canEditAll && canClaim" class="detail__notice">
            该任务尚未认领，认领后将自动指派给你并进入「进行中」。
          </div>
          <div v-else-if="!canEditAll && isOwn && task.status === 'DOING'" class="detail__notice">
            按实际进展更新进度；完成后调到 100% 再提交管理员审核。
          </div>
          <div v-else-if="!canEditAll && isOwn && task.status === 'REVIEW'" class="detail__notice">
            已提交审核，等待管理员确认；打回后任务会回到「进行中」。
          </div>
          <div v-else-if="!canEditAll && !isOwn" class="detail__notice">
            该任务由 {{ task.assignee || '其他成员' }} 负责，你只能查看。
          </div>
          <div v-if="progressDirty && canUpdateProgress" class="detail__quick-actions">
            <el-button size="small" type="primary" :loading="saving" @click="saveQuick">保存进度</el-button>
          </div>
          <div v-if="canSubmit" class="detail__quick-actions">
            <el-button
              size="small"
              type="primary"
              :loading="actionLoading"
              :disabled="progress < 100"
              @click="submitForReview"
            >
              {{ progress < 100 ? `再完成 ${100 - progress}% 后可提交` : '提交管理员审核' }}
            </el-button>
          </div>
        </div>

        <div class="detail__section">
          <h3>任务描述</h3>
          <p class="detail__desc">{{ task.description || '暂无描述' }}</p>
        </div>

        <div class="detail__section">
          <h3>属性</h3>
          <dl class="detail__props">
            <div>
              <dt>负责人</dt>
              <dd class="detail__assignee">
                <UserAvatar v-if="task.assignee" :name="task.assignee" size="sm" />
                <span>{{ task.assignee || '未指派' }}</span>
              </dd>
            </div>
            <div>
              <dt>优先级</dt>
              <dd>{{ priority?.label }}</dd>
            </div>
            <div>
              <dt>截止日期</dt>
              <dd>{{ formatDate(task.dueDate) }}</dd>
            </div>
            <div>
              <dt>标签</dt>
              <dd>
                <span v-if="!task.tags.length">—</span>
                <span v-for="tag in task.tags" :key="tag" class="task-tag">{{ tag }}</span>
              </dd>
            </div>
            <div>
              <dt>创建时间</dt>
              <dd>{{ formatDateTime(task.createdAt) }}</dd>
            </div>
          </dl>
        </div>

        <div v-if="canComment" class="detail__section">
          <h3>评论 <span class="detail__count">{{ task.commentCount }}</span></h3>
          <div v-if="commentsLoading" class="detail__muted">加载评论…</div>
          <div v-else-if="!comments.length" class="detail__muted">还没有评论，写下第一条进展说明。</div>
          <ul v-else class="comments">
            <li v-for="comment in comments" :key="comment.id" class="comments__item">
              <UserAvatar :name="comment.author" size="sm" />
              <div class="comments__body">
                <div class="comments__meta">
                  <b>{{ comment.author }}</b>
                  <span>{{ relative(comment.createdAt) }}</span>
                </div>
                <p>{{ comment.content }}</p>
              </div>
            </li>
          </ul>
          <div class="comments__form">
            <el-input
              v-model="commentDraft"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              placeholder="记录进展、提出阻塞或补充说明…"
            />
            <el-button type="primary" :loading="posting" :disabled="!commentDraft.trim()" @click="submitComment">
              发表评论
            </el-button>
          </div>
        </div>
        <div v-else class="detail__section">
          <h3>评论</h3>
          <p class="detail__muted">评论仅对任务负责人与管理员开放。</p>
        </div>
      </section>

      <footer class="detail__foot">
        <el-button v-if="canClaim" type="primary" :loading="actionLoading" @click="claimTask">认领任务</el-button>
        <template v-if="canReview">
          <el-button type="success" :loading="actionLoading" @click="reviewTask(true)">通过并放入已完成</el-button>
          <el-button type="danger" plain :loading="actionLoading" @click="reviewTask(false)">打回</el-button>
        </template>
        <el-button v-if="canEditAll" :icon="EditPen" @click="emit('edit', task)">编辑任务</el-button>
        <el-button v-if="canEditAll" type="danger" plain :icon="Delete" :loading="actionLoading" @click="removeTask">
          删除
        </el-button>
        <el-button text @click="emit('close')">关闭</el-button>
      </footer>
    </div>
  </el-drawer>
</template>

<style scoped>
.detail {
  display: flex;
  flex-direction: column;
  min-height: 100%;
  padding: 22px 24px;
}

.detail__badges {
  display: flex;
  align-items: center;
  gap: 7px;
}

.detail__id {
  margin-left: auto;
  font-size: 11px;
  color: var(--nb-text-3);
  font-family: var(--nb-font-mono);
}

.detail__title {
  margin-top: 12px;
  font-size: 20px;
  line-height: 1.4;
  letter-spacing: -0.02em;
}

.detail__sub {
  margin-top: 6px;
  font-size: 12px;
  color: var(--nb-text-3);
}

.detail__page {
  flex: 1;
  margin-top: 18px;
}

.detail__quick {
  padding: 14px;
  border-radius: 14px;
  background: var(--nb-surface-2);
  border: 1px solid var(--nb-border);
}

.detail__quick-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.detail__quick-row + .detail__quick-row {
  margin-top: 10px;
}

.detail__quick-row label {
  width: 40px;
  font-size: 12px;
  font-weight: 600;
  color: var(--nb-text-2);
}

.detail__quick-value {
  width: 40px;
  text-align: right;
  font-size: 12px;
  font-weight: 700;
  color: var(--nb-text-2);
}

.detail__notice {
  margin-top: 10px;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--nb-text-3);
}

.detail__quick-actions {
  margin-top: 12px;
}

.detail__section {
  margin-top: 22px;
}

.detail__section h3 {
  font-size: 13px;
  font-weight: 700;
  color: var(--nb-text-2);
  margin-bottom: 10px;
}

.detail__count {
  margin-left: 4px;
  color: var(--nb-text-3);
  font-weight: 500;
}

.detail__desc {
  font-size: 13px;
  line-height: 1.75;
  color: var(--nb-text-2);
  white-space: pre-wrap;
}

.detail__props {
  display: grid;
  gap: 10px;
}

.detail__props > div {
  display: flex;
  align-items: center;
  gap: 12px;
}

.detail__props dt {
  width: 76px;
  flex: none;
  font-size: 12px;
  color: var(--nb-text-3);
}

.detail__props dd {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
  color: var(--nb-text);
}

.detail__assignee {
  gap: 7px;
}

.detail__muted {
  font-size: 12.5px;
  color: var(--nb-text-3);
  padding: 8px 0;
}

.comments {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.comments__item {
  display: flex;
  gap: 10px;
}

.comments__body {
  flex: 1;
  min-width: 0;
}

.comments__meta {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.comments__meta b {
  font-size: 12.5px;
}

.comments__meta span {
  font-size: 11px;
  color: var(--nb-text-3);
}

.comments__body p {
  margin-top: 3px;
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--nb-text-2);
  white-space: pre-wrap;
  word-break: break-word;
}

.comments__form {
  margin-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: flex-end;
}

.detail__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 24px;
  padding-top: 16px;
  border-top: 1px solid var(--nb-border);
}
</style>