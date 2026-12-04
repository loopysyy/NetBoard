<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import UserAvatar from '../../components/UserAvatar.vue'
import { api, ApiError } from '../../api/client'
import type { AccountStatus, Role, UserAdmin } from '../../types'
import { accountStatusMeta, roleLabel } from '../../types'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()
const users = ref<UserAdmin[]>([])
const total = ref(0)
const loading = ref(true)
const keyword = ref('')
const status = ref<AccountStatus | ''>('')
const role = ref<Role | ''>('')

onMounted(load)

async function load(): Promise<void> {
  loading.value = true
  try {
    const response = await api.admin.users({
      status: status.value || undefined,
      role: role.value || undefined,
      q: keyword.value.trim() || undefined
    })
    users.value = response.items
    total.value = response.total
  } catch {
    ElMessage.error('无法加载成员列表')
  } finally {
    loading.value = false
  }
}

function formatDate(value: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

async function run(action: () => Promise<unknown>, message: string): Promise<void> {
  try {
    await action()
    ElMessage.success(message)
    await load()
  } catch (caught) {
    if (caught instanceof ApiError) {
      if (caught.code === 'SELF_ACTION_FORBIDDEN') ElMessage.warning('不能对自己的账号执行该操作')
      else if (caught.code === 'LAST_ADMIN') ElMessage.warning('系统必须保留至少一名管理员')
      else ElMessage.error(caught.message)
    } else {
      ElMessage.error('操作失败')
    }
  }
}

function confirmToggle(user: UserAdmin): void {
  const disabling = user.status === 'ACTIVE'
  void ElMessageBox.confirm(
    disabling ? `禁用 ${user.nickname} 后，其将无法登录。确定继续？` : `启用 ${user.nickname} 的账号？`,
    disabling ? '禁用账号' : '启用账号',
    { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' }
  )
    .then(() => run(() => api.admin.updateUser(user.id, { status: disabling ? 'DISABLED' : 'ACTIVE' }), disabling ? '账号已禁用' : '账号已启用'))
    .catch(() => undefined)
}

function toggleRole(user: UserAdmin): void {
  const next: Role = user.role === 'ADMIN' ? 'MEMBER' : 'ADMIN'
  void ElMessageBox.confirm(
    `将 ${user.nickname} 的角色改为「${roleLabel(next)}」？`,
    '变更角色',
    { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' }
  )
    .then(() => run(() => api.admin.updateUser(user.id, { role: next }), '角色已更新'))
    .catch(() => undefined)
}
</script>

<template>
  <div class="admin-page">
    <header class="admin-page__head">
      <div>
        <h1>成员管理</h1>
        <p>共 {{ total }} 个账号。角色决定权限，状态决定能否登录。</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <section class="nb-card filter-bar">
      <el-input v-model="keyword" placeholder="搜索用户名、昵称或部门" :prefix-icon="Search" clearable @keyup.enter="load" />
      <el-select v-model="status" clearable placeholder="全部状态" size="default" @change="load">
        <el-option label="已启用" value="ACTIVE" />
        <el-option label="待审核" value="PENDING" />
        <el-option label="已禁用" value="DISABLED" />
        <el-option label="已拒绝" value="REJECTED" />
      </el-select>
      <el-select v-model="role" clearable placeholder="全部角色" @change="load">
        <el-option label="管理员" value="ADMIN" />
        <el-option label="成员" value="MEMBER" />
      </el-select>
      <el-button type="primary" @click="load">查询</el-button>
    </section>

    <section class="nb-card table-card">
      <table class="member-table">
        <thead>
          <tr>
            <th>成员</th>
            <th>角色</th>
            <th>状态</th>
            <th>任务</th>
            <th>最近登录</th>
            <th class="right">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="user in users" :key="user.id">
            <td>
              <div class="member-cell">
                <UserAvatar :name="user.nickname" size="sm" />
                <div>
                  <b>{{ user.nickname }} <i v-if="user.online" class="online-dot" /></b>
                  <small>@{{ user.username }} · {{ user.department || '未填写部门' }}</small>
                </div>
              </div>
            </td>
            <td><span class="nb-pill" :class="user.role === 'ADMIN' ? 'tone-high' : 'tone-low'">{{ roleLabel(user.role) }}</span></td>
            <td><span class="nb-pill" :class="`tone-${accountStatusMeta(user.status).tone}`">{{ accountStatusMeta(user.status).label }}</span></td>
            <td>{{ user.taskCount }}</td>
            <td class="muted">{{ formatDate(user.lastLoginAt) }}</td>
            <td class="right actions-cell">
              <template v-if="user.status === 'PENDING'">
                <el-button link type="success" @click="run(() => api.admin.approve(user.id), '已通过审核')">通过</el-button>
                <el-button link @click="run(() => api.admin.reject(user.id), '已拒绝')">拒绝</el-button>
              </template>
              <template v-else>
                <template v-if="user.id === auth.user?.id">
                  <span class="muted">当前账号</span>
                </template>
                <template v-else>
                  <el-button link @click="confirmToggle(user)">{{ user.status === 'ACTIVE' ? '禁用' : '启用' }}</el-button>
                  <el-button link @click="toggleRole(user)">
                    {{ user.role === 'ADMIN' ? '设为成员' : '设为管理员' }}
                  </el-button>
                </template>
              </template>
            </td>
          </tr>
          <tr v-if="!users.length">
            <td colspan="6" class="empty-row">没有符合条件的成员</td>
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
  max-width: 280px;
}

.table-card {
  margin-top: 12px;
  padding: 4px 18px 8px;
  overflow-x: auto;
}

.member-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.member-table th {
  text-align: left;
  font-size: 11px;
  font-weight: 600;
  color: var(--nb-text-3);
  padding: 12px 10px;
  border-bottom: 1px solid var(--nb-border);
  white-space: nowrap;
}

.member-table td {
  padding: 11px 10px;
  border-bottom: 1px solid var(--nb-border);
  vertical-align: middle;
}

.member-table tr:last-child td {
  border-bottom: none;
}

.member-cell {
  display: flex;
  align-items: center;
  gap: 9px;
}

.member-cell b {
  font-size: 12.5px;
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.member-cell small {
  display: block;
  font-size: 10.5px;
  color: var(--nb-text-3);
  margin-top: 1px;
}

.online-dot {
  width: 6px;
  height: 6px;
  border-radius: 99px;
  background: #10b981;
  display: inline-block;
}

.muted {
  color: var(--nb-text-3);
  font-size: 11.5px;
}

.right {
  text-align: right;
}

.actions-cell {
  white-space: nowrap;
}

.empty-row {
  text-align: center;
  padding: 36px 0 !important;
  color: var(--nb-text-3);
}
</style>