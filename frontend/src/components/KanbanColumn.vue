<script setup lang="ts">
import { ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import TaskCard from './TaskCard.vue'
import type { StatusMeta, Task } from '../types'

const props = defineProps<{
  meta: StatusMeta
  tasks: Task[]
  selectedId: string | null
  canDrag: boolean
  canAdd: boolean
  isAdmin: boolean
  selfId: string | null
}>()

const emit = defineEmits<{
  (e: 'select', task: Task): void
  (e: 'drop', taskId: string, status: StatusMeta['value']): void
  (e: 'add', status: StatusMeta['value']): void
  (e: 'claim', task: Task): void
  (e: 'submit', task: Task): void
  (e: 'approve', task: Task): void
  (e: 'reject', task: Task): void
}>()

const dragActive = ref(false)

function onDragOver(event: DragEvent): void {
  if (!props.canDrag) return
  event.preventDefault()
  if (event.dataTransfer) event.dataTransfer.dropEffect = 'move'
  dragActive.value = true
}

function onDrop(event: DragEvent): void {
  dragActive.value = false
  if (!props.canDrag) return
  event.preventDefault()
  const taskId = event.dataTransfer?.getData('text/plain')
  if (taskId) emit('drop', taskId, props.meta.value)
}
</script>

<template>
  <section
    class="kanban-col"
    :class="[`tone-${meta.tone}`, { 'is-drag-over': dragActive }]"
    @dragover="onDragOver"
    @dragleave.self="dragActive = false"
    @drop="onDrop"
  >
    <header class="kanban-col__head">
      <span class="kanban-col__dot" />
      <div class="kanban-col__titles">
        <h2>{{ meta.label }}</h2>
        <p>{{ meta.hint }}</p>
      </div>
      <span class="kanban-col__count">{{ tasks.length }}</span>
    </header>

    <div class="kanban-col__body">
      <TaskCard
        v-for="task in tasks"
        :key="task.id"
        :task="task"
        :can-drag="canDrag"
        :selected="task.id === selectedId"
        :is-admin="isAdmin"
        :self-id="selfId"
        @select="emit('select', $event)"
        @claim="emit('claim', $event)"
        @submit="emit('submit', $event)"
        @approve="emit('approve', $event)"
        @reject="emit('reject', $event)"
      />
      <div v-if="!tasks.length" class="nb-empty">
        <span>暂无任务</span>
      </div>
    </div>

    <button v-if="canAdd" type="button" class="kanban-col__add" @click="emit('add', meta.value)">
      <el-icon :size="14"><Plus /></el-icon>
      添加任务
    </button>
  </section>
</template>

<style scoped>
.kanban-col {
  display: flex;
  flex-direction: column;
  min-width: 0;
  border-radius: 16px;
  background: var(--nb-column-tint, var(--nb-surface-2));
  border: 1px solid transparent;
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.kanban-col.tone-todo {
  --nb-column-tint: #eef2ff;
}

.kanban-col.tone-doing {
  --nb-column-tint: #e9f5ff;
}

.kanban-col.tone-review {
  --nb-column-tint: #fef6e7;
}

.kanban-col.tone-done {
  --nb-column-tint: #ecfdf3;
}

html.dark .kanban-col.tone-todo {
  --nb-column-tint: #151a33;
}

html.dark .kanban-col.tone-doing {
  --nb-column-tint: #0f2233;
}

html.dark .kanban-col.tone-review {
  --nb-column-tint: #2a2113;
}

html.dark .kanban-col.tone-done {
  --nb-column-tint: #10281f;
}

.kanban-col.is-drag-over {
  border-color: var(--nb-brand);
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.12);
}

.kanban-col__head {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 14px 14px 10px;
}

.kanban-col__dot {
  width: 9px;
  height: 9px;
  border-radius: 99px;
  background: var(--nb-col-accent, #6366f1);
  box-shadow: 0 0 0 4px rgba(99, 102, 241, 0.12);
  flex: none;
}

.kanban-col.tone-todo .kanban-col__dot {
  --nb-col-accent: #6366f1;
}

.kanban-col.tone-doing .kanban-col__dot {
  --nb-col-accent: #0ea5e9;
}

.kanban-col.tone-review .kanban-col__dot {
  --nb-col-accent: #f59e0b;
}

.kanban-col.tone-done .kanban-col__dot {
  --nb-col-accent: #10b981;
}

.kanban-col__titles {
  min-width: 0;
  flex: 1;
}

.kanban-col__titles h2 {
  font-size: 13.5px;
  font-weight: 700;
}

.kanban-col__titles p {
  font-size: 11px;
  color: var(--nb-text-3);
  margin-top: 1px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.kanban-col__count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 24px;
  height: 22px;
  padding: 0 7px;
  border-radius: 7px;
  font-size: 11.5px;
  font-weight: 700;
  color: var(--nb-text-2);
  background: rgba(255, 255, 255, 0.75);
}

html.dark .kanban-col__count {
  background: rgba(255, 255, 255, 0.06);
}

.kanban-col__body {
  flex: 1;
  min-height: 80px;
  max-height: calc(100vh - 330px);
  overflow-y: auto;
  padding: 2px 10px 8px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.kanban-col__add {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  width: calc(100% - 20px);
  margin: 0 10px 10px;
  padding: 8px;
  border: 1px dashed var(--nb-border-strong);
  border-radius: 10px;
  background: transparent;
  color: var(--nb-text-3);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.16s ease;
}

.kanban-col__add:hover {
  color: var(--nb-brand);
  border-color: var(--nb-brand);
  background: rgba(79, 70, 229, 0.06);
}
</style>