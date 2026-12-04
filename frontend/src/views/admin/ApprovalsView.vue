<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Check, Refresh, Close } from '@element-plus/icons-vue'
import UserAvatar from '../../components/UserAvatar.vue'
import { api, ApiError } from '../../api/client'
import type { UserAdmin } from '../../types'

const users = ref<UserAdmin[]>([])
const loading = ref(true)
const acting = ref<string | null>(null)

onMounted(load)

async function load(): Promise<void> {
  loading.value = true
  try {
    const response = await api.admin.users({ status: 'PENDING' })
    users.value = response.items
  } catch {
    ElMessage.error('无法加载待审核账号')
  } finally {
    loading.value = false
  }
}

function formatDate(value: string): string {
  const date = new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

async function approve(user: UserAdmin): Promise<void> {
  acting.value = user.id
  try {
    await api.admin.approve(user.id)
    ElMessage.success(`已通过 ${user.nickname} 的注册`)
    await load()
  } catch (caught) {
    ElMessage.error(caught instanceof ApiError ? caught.message : '操作失败')
  } finally {
    acting.value = null
  }
}

async function reject(user: UserAdmin): Promise<void> {
  try {
    await ElMessageBox.confirm(`确定拒绝 ${user.nickname}（@${user.username}）的注册吗？`, '拒绝注册', {
      type: 'warning',
      confirmButtonText: '拒绝',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  acting.value = user.id
  try {
    await api.admin.reject(user.id)
    ElMessage.success('已拒绝该注册')
    await load()
  } catch (caught) {
    ElMessage.error(caught instanceof ApiError ? caught.message : '操作失败')
  } finally {
    acting.value = null
  }
}
</script>

<template>
  <div class="admin-page">
    <header class="admin-page__head">
      <div>
        <h1>注册审核</h1>
        <p>通过加入码注册的账号需要管理员确认后才能登录。</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <section class="nb-card table-card">
      <div v-if="loading" class="table-empty">加载中…</div>
      <div v-else-if="!users.length" class="table-empty">
        <b>暂无待审核账号</b>
        <span>新成员注册后会出现在这里。</span>
      </div>
      <ul v-else class="approval-list">
        <li v-for="user in users" :key="user.id" class="approval">
          <UserAvatar :name="user.nickname" size="lg" />
          <div class="approval__body">
            <div class="approval__title">
              <b>{{ user.nickname }}</b>
              <span>@{{ user.username }}</span>
              <span class="nb-pill tone-pending">待审核</span>
            </div>
            <p>
              {{ user.department || '未填写部门' }} · {{ user.email || '未填写邮箱' }} · 注册于
              {{ formatDate(user.createdAt) }}
            </p>
            <p v-if="user.bio" class="approval__bio">{{ user.bio }}</p>
          </div>
          <div class="approval__actions">
            <el-button type="success" :icon="Check" :loading="acting === user.id" @click="approve(user)">通过</el-button>
            <el-button :icon="Close" :loading="acting === user.id" @click="reject(user)">拒绝</el-button>
          </div>
        </li>
      </ul>
    </section>
  </div>
</template>

<style scoped>
.table-card {
  margin-top: 18px;
  padding: 8px 20px;
}

.table-empty {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: center;
  padding: 48px 0;
  color: var(--nb-text-3);
  font-size: 12.5px;
}

.table-empty b {
  font-size: 14px;
  color: var(--nb-text-2);
}

.approval-list {
  display: flex;
  flex-direction: column;
}

.approval {
  display: flex;
  gap: 14px;
  align-items: flex-start;
  padding: 16px 0;
}

.approval + .approval {
  border-top: 1px solid var(--nb-border);
}

.approval__body {
  flex: 1;
  min-width: 0;
}

.approval__title {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.approval__title b {
  font-size: 13.5px;
}

.approval__title > span:nth-child(2) {
  font-size: 11.5px;
  color: var(--nb-text-3);
}

.approval__body p {
  margin-top: 5px;
  font-size: 11.5px;
  line-height: 1.6;
  color: var(--nb-text-3);
}

.approval__bio {
  color: var(--nb-text-2) !important;
}

.approval__actions {
  display: flex;
  gap: 8px;
  flex: none;
}
</style>