<script setup lang="ts">
import { computed } from 'vue'
import { Calendar, ChatDotRound } from '@element-plus/icons-vue'
import UserAvatar from './UserAvatar.vue'
import type { Task } from '../types'
import { PRIORITY_META } from '../types'

const props = withDefaults(
  defineProps<{
    task: Task
    canDrag?: boolean
    selected?: boolean
    isAdmin?: boolean
    selfId?: string | null
  }>(),
  { canDrag: false, selected: false, isAdmin: false, selfId: null }
)

const emit = defineEmits<{
  (e: 'select', task: Task): void
  (e: 'dragstart', task: Task, event: DragEvent): void
  (e: 'claim', task: Task): void
  (e: 'submit', task: Task): void
  (e: 'approve', task: Task): void
  (e: 'reject', task: Task): void
}>()

const claimable = computed(() => !props.isAdmin && props.task.status === 'TODO' && !props.task.assigneeUserId)
const submittable = computed(
  () => !props.isAdmin && props.task.status === 'DOING' && !!props.selfId && props.task.assigneeUserId === props.selfId
)
const reviewable = computed(() => props.isAdmin && props.task.status === 'REVIEW')

function act(event: MouseEvent, name: 'claim' | 'submit' | 'approve' | 'reject'): void {
  event.stopPropagation()
  if (name === 'claim') emit('claim', props.task)
  else if (name === 'submit') emit('submit', props.task)
  else if (name === 'approve') emit('approve', props.task)
  else emit('reject', props.task)
}

const priority = computed(() => PRIORITY_META[props.task.priority])

const overdue = computed(() => {
  if (!props.task.dueDate || props.task.status === 'DONE') return false
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return new Date(`${props.task.dueDate}T00:00:00`).getTime() < today.getTime()
})

const dueLabel = computed(() => {
  if (!props.task.dueDate) return ''
  const date = new Date(`${props.task.dueDate}T00:00:00`)
  return `${date.getMonth() + 1}月${date.getDate()}日`
})

function onDragStart(event: DragEvent): void {
  if (!props.canDrag) {
    event.preventDefault()
    return
  }
  event.dataTransfer?.setData('text/plain', props.task.id)
  if (event.dataTransfer) event.dataTransfer.effectAllowed = 'move'
  emit('dragstart', props.task, event)
}
</script>

<template>
  <article
    class="task-card"
    :class="{ 'is-selected': selected, 'is-draggable': canDrag }"
    :draggable="canDrag"
    tabindex="0"
    @click="emit('select', task)"
    @keydown.enter="emit('select', task)"
    @dragstart="onDragStart"
  >
    <header class="task-card__head">
      <span class="nb-pill" :class="`tone-${priority.tone}`">{{ priority.label }}</span>
      <span v-if="task.status === 'TODO' && !task.assigneeUserId" class="task-card__claim">待认领</span>
      <span v-if="task.tags.length" class="task-card__tags">
        <span v-for="tag in task.tags.slice(0, 2)" :key="tag" class="task-tag">{{ tag }}</span>
      </span>
    </header>

    <h3 class="task-card__title">{{ task.title }}</h3>
    <p v-if="task.description" class="task-card__desc">{{ task.description }}</p>

    <div v-if="task.progress > 0" class="task-progress">
      <span class="task-progress__track"><i :style="{ width: `${task.progress}%` }" /></span>
      <span class="task-progress__value">{{ task.progress }}%</span>
    </div>

    <footer class="task-card__foot">
      <span class="task-card__assignee">
        <UserAvatar v-if="task.assignee" :name="task.assignee" size="sm" />
        <span v-else class="avatar-placeholder">?</span>
        <span>{{ task.assignee || '未指派' }}</span>
      </span>
      <span class="task-card__meta">
        <el-icon v-if="task.commentCount" :size="13"><ChatDotRound /></el-icon>
        <span v-if="task.commentCount">{{ task.commentCount }}</span>
        <span v-if="task.dueDate" class="task-card__due" :class="{ overdue }">
          <el-icon :size="13"><Calendar /></el-icon>
          {{ dueLabel }}
        </span>
      </span>
    </footer>

    <div v-if="claimable || submittable || reviewable" class="task-card__actions">
      <button v-if="claimable" type="button" class="task-action task-action--primary" @click="act($event, 'claim')">
        认领任务
      </button>
      <button
        v-if="submittable"
        type="button"
        class="task-action task-action--primary"
        :disabled="task.progress < 100"
        :title="task.progress < 100 ? '进度达到 100% 后可提交审核' : '提交给管理员审核'"
        @click="act($event, 'submit')"
      >
        {{ task.progress < 100 ? `再完成 ${100 - task.progress}%` : '提交审核' }}
      </button>
      <template v-if="reviewable">
        <button type="button" class="task-action task-action--ok" @click="act($event, 'approve')">通过</button>
        <button type="button" class="task-action task-action--reject" @click="act($event, 'reject')">打回</button>
      </template>
    </div>
  </article>
</template>

<style scoped>
.task-card {
  position: relative;
  padding: 12px 13px 11px;
  border-radius: 13px;
  background: var(--nb-surface);
  border: 1px solid var(--nb-border);
  box-shadow: var(--nb-shadow-sm);
  cursor: pointer;
  transition: transform 0.16s ease, box-shadow 0.16s ease, border-color 0.16s ease;
  outline: none;
}

.task-card:hover {
  transform: translateY(-2px);
  border-color: var(--nb-border-strong);
  box-shadow: 0 12px 24px rgba(15, 23, 42, 0.09);
}

.task-card.is-selected {
  border-color: var(--nb-brand);
  box-shadow: 0 0 0 2px rgba(79, 70, 229, 0.16), 0 12px 24px rgba(79, 70, 229, 0.12);
}

.task-card.is-draggable {
  cursor: grab;
}

.task-card.is-draggable:active {
  cursor: grabbing;
}

.task-card__head {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 7px;
}

.task-card__tags {
  display: inline-flex;
  gap: 4px;
  min-width: 0;
  overflow: hidden;
}

.task-tag {
  padding: 1px 7px;
  border-radius: 6px;
  font-size: 10.5px;
  font-weight: 600;
  color: var(--nb-text-2);
  background: var(--nb-surface-2);
  border: 1px solid var(--nb-border);
  white-space: nowrap;
}

.task-card__title {
  font-size: 13.5px;
  font-weight: 650;
  line-height: 1.45;
  color: var(--nb-text);
}

.task-card__desc {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.55;
  color: var(--nb-text-3);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.task-progress {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 9px;
}

.task-progress__track {
  flex: 1;
  height: 4px;
  border-radius: 99px;
  background: var(--nb-surface-2);
  overflow: hidden;
}

.task-progress__track i {
  display: block;
  height: 100%;
  border-radius: 99px;
  background: linear-gradient(90deg, #6366f1, #22d3ee);
}

.task-progress__value {
  font-size: 10.5px;
  font-weight: 700;
  color: var(--nb-text-3);
}

.task-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 10px;
}

.task-card__assignee {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  color: var(--nb-text-2);
  min-width: 0;
}

.task-card__assignee span:last-child {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.avatar-placeholder {
  width: 24px;
  height: 24px;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--nb-surface-2);
  border: 1px dashed var(--nb-border-strong);
  color: var(--nb-text-3);
  font-size: 11px;
  font-weight: 600;
}

.task-card__meta {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  color: var(--nb-text-3);
  font-size: 11px;
}

.task-card__due {
  display: inline-flex;
  align-items: center;
  gap: 3px;
}

.task-card__due.overdue {
  color: var(--nb-danger);
  font-weight: 600;
}

.task-card__claim {
  padding: 1px 7px;
  border-radius: 6px;
  font-size: 10.5px;
  font-weight: 650;
  color: #0f766e;
  background: #ccfbf1;
  border: 1px solid #99f6e4;
}

.task-card__actions {
  display: flex;
  gap: 6px;
  margin-top: 9px;
  padding-top: 9px;
  border-top: 1px dashed var(--nb-border);
}

.task-action {
  flex: 1;
  padding: 5px 8px;
  border-radius: 8px;
  font-size: 11.5px;
  font-weight: 650;
  cursor: pointer;
  border: 1px solid transparent;
  transition: all 0.15s ease;
}

.task-action--primary {
  color: #fff;
  background: var(--nb-brand);
}

.task-action--primary:hover:not(:disabled) {
  filter: brightness(1.06);
}

.task-action--primary:disabled {
  cursor: not-allowed;
  color: var(--nb-text-3);
  background: var(--nb-surface-2);
  border-color: var(--nb-border);
}

.task-action--ok {
  color: #047857;
  background: #d1fae5;
  border-color: #a7f3d0;
}

.task-action--ok:hover {
  background: #a7f3d0;
}

.task-action--reject {
  color: #b91c1c;
  background: #fee2e2;
  border-color: #fecaca;
}

.task-action--reject:hover {
  background: #fecaca;
}
</style>