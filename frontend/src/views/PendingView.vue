<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import ThemeToggle from '../components/ThemeToggle.vue'

const auth = useAuthStore()
const router = useRouter()

onMounted(async () => {
  if (!auth.isAuthenticated) {
    await router.replace({ name: 'login' })
    return
  }
  if (auth.user?.status !== 'PENDING') {
    await router.replace({ name: 'board' })
  }
})

async function check(): Promise<void> {
  await auth.refreshUser()
  if (auth.user?.status === 'ACTIVE') {
    await router.replace(auth.isAdmin ? { name: 'admin-overview' } : { name: 'board' })
  }
}
</script>

<template>
  <div class="pending-shell">
    <div class="auth-corner"><ThemeToggle /></div>
    <div class="pending-card nb-card">
      <span class="pending-badge">审核中</span>
      <h1>账号等待管理员审核</h1>
      <p>
        账号 <b>{{ auth.user?.nickname }}</b> 已提交，管理员通过后即可进入工作台。审核结果以管理员操作为准。
      </p>
      <div class="pending-actions">
        <el-button type="primary" @click="check">刷新状态</el-button>
        <el-button text @click="auth.logout().then(() => router.replace({ name: 'login' }))">退出登录</el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.pending-shell {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background:
    radial-gradient(800px 400px at 20% 0%, rgba(99, 102, 241, 0.16), transparent 60%),
    var(--nb-bg);
}

.pending-card {
  width: min(520px, 100%);
  padding: 40px;
  text-align: center;
  animation: nb-fade-up 0.4s ease both;
}

.pending-badge {
  display: inline-flex;
  padding: 4px 10px;
  border-radius: 999px;
  background: #fef3c7;
  color: #b45309;
  font-size: 12px;
  font-weight: 700;
  margin-bottom: 18px;
}

.pending-card h1 {
  font-size: 24px;
  letter-spacing: -0.02em;
}

.pending-card p {
  margin-top: 12px;
  color: var(--nb-text-2);
  line-height: 1.75;
}

.pending-actions {
  margin-top: 28px;
  display: flex;
  justify-content: center;
  gap: 10px;
}
</style>