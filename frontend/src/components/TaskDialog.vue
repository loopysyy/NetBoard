<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { api, ApiError } from '../api/client'
import { useBoardStore } from '../stores/board'
import type { Priority, Task, TaskStatus, UserAdmin } from '../types'
import { PRIORITY_OPTIONS, STATUS_OPTIONS } from '../types'

const props = defineProps<{ modelValue: boolean; task?: Task | null; defaultStatus?: TaskStatus }>()
const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'saved', task: Task, created: boolean): void
}>()

const board = useBoardStore()

const form = reactive({
  title: '',
  description: '',
  status: 'TODO' as TaskStatus,
  priority: 'MEDIUM' as Priority,
  assigneeUserId: '',
  dueDate: '',
  progress: 0,
  tags: [] as string[]
})

const members = ref<UserAdmin[]>([])
const loadingMembers = ref(false)
const submitting = ref(false)
const error = ref('')

const isEdit = computed(() => !!props.task)

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    error.value = ''
    const task = props.task
    if (task) {
      form.title = task.title
      form.description = task.description ?? ''
      form.status = task.status
      form.priority = task.priority
      form.assigneeUserId = task.assigneeUserId ?? ''
      form.dueDate = task.dueDate ?? ''
      form.progress = task.progress
      form.tags = [...task.tags]
    } else {
      form.title = ''
      form.description = ''
      form.status = props.defaultStatus ?? 'TODO'
      form.priority = 'MEDIUM'
      form.assigneeUserId = ''
      form.dueDate = ''
      form.progress = 0
      form.tags = []
    }
    void loadMembers()
  },
  { immediate: true }
)

async function loadMembers(): Promise<void> {
  loadingMembers.value = true
  try {
    const response = await api.admin.users({ status: 'ACTIVE' })
    members.value = response.items
  } catch {
    members.value = []
  } finally {
    loadingMembers.value = false
  }
}

function validate(): string {
  const title = form.title.trim()
  if (!title) return '请输入任务标题'
  if ([...title].length > 60) return '标题最多 60 个字符'
  if ([...form.description].length > 500) return '描述最多 500 个字符'
  if (form.progress < 0 || form.progress > 100) return '进度需在 0–100 之间'
  if (form.tags.length > 5) return '标签最多 5 个'
  if (form.tags.some((tag) => !tag.trim() || [...tag].length > 16)) return '每个标签需为 1–16 个字符'
  return ''
}

function describe(caught: unknown): string {
  if (!(caught instanceof ApiError)) return '保存失败，请稍后重试'
  if (caught.code === 'VERSION_CONFLICT') return '任务已被他人更新，请关闭后重新打开再编辑'
  if (caught.code === 'TASK_LIMIT_REACHED') return '任务数量已达上限（200 条），请先完成或删除部分任务'
  if (caught.code === 'VALIDATION_ERROR') {
    const fields = caught.details.fields as Record<string, string> | undefined
    return fields ? Object.values(fields)[0] ?? '请检查填写内容' : '请检查填写内容'
  }
  return caught.message || '保存失败'
}

function close(): void {
  emit('update:modelValue', false)
}

async function submit(): Promise<void> {
  error.value = validate()
  if (error.value) return
  submitting.value = true
  const payload = {
    title: form.title.trim(),
    description: form.description.trim() || null,
    status: form.status,
    priority: form.priority,
    assigneeUserId: form.assigneeUserId || null,
    dueDate: form.dueDate || null,
    progress: form.progress,
    tags: form.tags.map((tag) => tag.trim()).filter(Boolean)
  }
  try {
    const response = props.task
      ? await api.tasks.update(props.task.id, props.task.version, payload)
      : await api.tasks.create(payload)
    board.upsert(response.task)
    board.boardSeq = Math.max(board.boardSeq, response.boardSeq)
    ElMessage.success(props.task ? '任务已更新' : '任务已创建')
    emit('saved', response.task, !props.task)
    close()
  } catch (caught) {
    error.value = describe(caught)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="isEdit ? '编辑任务' : '新建任务'"
    width="620px"
    class="nb-dialog"
    append-to-body
    @close="close"
  >
    <form class="task-form" @submit.prevent="submit">
      <div class="task-form__field">
        <label>标题 <i>*</i></label>
        <el-input v-model="form.title" maxlength="60" show-word-limit placeholder="用一句话描述任务目标" />
      </div>

      <div class="task-form__field">
        <label>描述</label>
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
          placeholder="补充背景、验收标准或依赖项"
        />
      </div>

      <div class="task-form__grid">
        <div class="task-form__field">
          <label>状态</label>
          <el-select v-model="form.status">
            <el-option v-for="option in STATUS_OPTIONS" :key="option.value" :label="option.label" :value="option.value" />
          </el-select>
        </div>
        <div class="task-form__field">
          <label>优先级</label>
          <el-select v-model="form.priority">
            <el-option v-for="option in PRIORITY_OPTIONS" :key="option.value" :label="option.label" :value="option.value" />
          </el-select>
        </div>
      </div>

      <div class="task-form__grid">
        <div class="task-form__field">
          <label>负责人</label>
          <el-select v-model="form.assigneeUserId" clearable :loading="loadingMembers" placeholder="未指派">
            <el-option v-for="member in members" :key="member.id" :label="`${member.nickname}（${member.username}）`" :value="member.id" />
          </el-select>
          <span class="task-form__hint">留空则进入待处理，由成员自行认领</span>
        </div>
        <div class="task-form__field">
          <label>截止日期</label>
          <el-date-picker v-model="form.dueDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" style="width: 100%" />
        </div>
      </div>

      <div class="task-form__field">
        <label>进度 <span class="task-form__hint">{{ form.progress }}%</span></label>
        <el-slider v-model="form.progress" :step="5" />
      </div>

      <div class="task-form__field">
        <label>标签 <span class="task-form__hint">最多 5 个，回车创建</span></label>
        <el-select v-model="form.tags" multiple filterable allow-create default-first-option :multiple-limit="5" placeholder="如：后端、接口、文档">
          <el-option v-for="tag in form.tags" :key="tag" :label="tag" :value="tag" />
        </el-select>
      </div>

      <div v-if="error" class="task-form__error">{{ error }}</div>
    </form>

    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">{{ isEdit ? '保存修改' : '创建任务' }}</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.task-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.task-form__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.task-form__field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.task-form__field label {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--nb-text-2);
}

.task-form__field label i {
  color: var(--nb-danger);
  font-style: normal;
}

.task-form__hint {
  margin-left: 4px;
  font-weight: 500;
  color: var(--nb-text-3);
}

.task-form__error {
  padding: 9px 12px;
  border-radius: 9px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #b91c1c;
  font-size: 12.5px;
}
</style>