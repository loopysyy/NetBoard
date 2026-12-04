<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
import ThemeToggle from '../components/ThemeToggle.vue'
import { ApiError } from '../api/client'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const form = reactive({ username: '', password: '' })
const loading = ref(false)
const error = ref('')

function describe(errorCaught: unknown): string {
  if (!(errorCaught instanceof ApiError)) return '无法连接服务，请稍后重试'
  switch (errorCaught.code) {
    case 'INVALID_CREDENTIALS':
      return '用户名或密码不正确'
    case 'ACCOUNT_PENDING':
      return '账号正在等待管理员审核，审核通过后即可登录'
    case 'ACCOUNT_DISABLED':
      return '该账号已被停用，请联系管理员'
    case 'RATE_LIMITED':
      return '尝试过于频繁，请稍后再试'
    default:
      return errorCaught.message || '登录失败，请稍后重试'
  }
}

async function submit(): Promise<void> {
  error.value = ''
  if (!form.username.trim() || !form.password) {
    error.value = '请输入用户名和密码'
    return
  }
  loading.value = true
  try {
    const user = await auth.login(form.username.trim(), form.password)
    if (user.status === 'PENDING') {
      await router.replace({ name: 'pending' })
      return
    }
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    if (redirect) {
      await router.replace(redirect)
    } else {
      await router.replace(user.role === 'ADMIN' ? { name: 'admin-overview' } : { name: 'board' })
    }
  } catch (caught) {
    error.value = describe(caught)
    ElMessage.closeAll()
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-shell">
    <div class="auth-corner"><ThemeToggle /></div>

    <section class="auth-brand">
      <div class="auth-brand__logo">
        <span class="auth-logo-mark">N</span>
        <span>NetBoard</span>
      </div>

      <div class="auth-brand__body">
        <h1>把团队任务<br />放进同一个节奏里</h1>
        <p>一块局域网看板，连接负责人、进度与验收。任务流转实时可见，权限与分工清晰可查。</p>

        <div class="auth-mock" aria-hidden="true">
          <div class="auth-mock__col">
            <div class="auth-mock__head"><i style="background: #818cf8" />待处理</div>
            <div class="auth-mock__card"><b /><span /></div>
            <div class="auth-mock__card"><b style="width: 64%" /><span style="width: 42%" /></div>
          </div>
          <div class="auth-mock__col">
            <div class="auth-mock__head"><i style="background: #38bdf8" />进行中</div>
            <div class="auth-mock__card"><b style="width: 74%" /><span /></div>
            <div class="auth-mock__card"><b style="width: 52%" /><span style="width: 66%" /></div>
          </div>
          <div class="auth-mock__col">
            <div class="auth-mock__head"><i style="background: #34d399" />已完成</div>
            <div class="auth-mock__card"><b style="width: 58%" /><span style="width: 48%" /></div>
            <div class="auth-mock__foot">
              <span class="auth-mock__chip" />
              <span class="auth-mock__chip" />
            </div>
          </div>
        </div>
      </div>

      <div class="auth-brand__foot">NetBoard · 局域网协作任务看板</div>
    </section>

    <section class="auth-panel">
      <div class="auth-card">
        <p class="auth-card__eyebrow">Workspace</p>
        <h2>登录工作台</h2>
        <p class="auth-card__lead">使用组织分配的账号进入看板。</p>

        <form class="auth-form" @submit.prevent="submit">
          <el-input
            v-model="form.username"
            size="large"
            placeholder="用户名"
            :prefix-icon="User"
            autocomplete="username"
          />
          <el-input
            v-model="form.password"
            size="large"
            type="password"
            placeholder="密码"
            :prefix-icon="Lock"
            show-password
            autocomplete="current-password"
            @keyup.enter="submit"
          />

          <div v-if="error" class="auth-error">{{ error }}</div>

          <div class="auth-actions">
            <el-button type="primary" size="large" :loading="loading" native-type="submit">登录</el-button>
            <p class="auth-alt">
              还没有账号？
              <RouterLink :to="{ name: 'register' }">使用加入码注册</RouterLink>
            </p>
          </div>
        </form>

        <div class="auth-meta">
          <span><i class="dot" />账号由组织管理员分配</span>
          <span><i class="dot" />局域网内实时同步</span>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.auth-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  margin-top: 28px;
  padding-top: 20px;
  border-top: 1px solid var(--nb-border);
  font-size: 12px;
  letter-spacing: 0.01em;
  color: var(--nb-text-3);
}

.auth-meta span {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}

.auth-meta .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--nb-success, #16a34a);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--nb-success, #16a34a) 16%, transparent);
}
</style>