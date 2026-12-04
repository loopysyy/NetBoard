<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Lock, Postcard, User } from '@element-plus/icons-vue'
import ThemeToggle from '../components/ThemeToggle.vue'
import { ApiError } from '../api/client'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()

const form = reactive({
  username: '',
  nickname: '',
  password: '',
  confirm: '',
  joinCode: '',
  email: '',
  department: ''
})
const loading = ref(false)
const error = ref('')
const submitted = ref(false)

const passwordHint = computed(() => (form.password && form.password.length < 8 ? '密码至少 8 位' : ''))

function validate(): string {
  if (!/^[A-Za-z][A-Za-z0-9_.-]{3,19}$/.test(form.username.trim())) {
    return '用户名需为 4–20 位，以字母开头，可含字母、数字、下划线、点或短横线'
  }
  if (form.nickname.trim().length < 2 || form.nickname.trim().length > 16) {
    return '昵称长度需为 2–16 个字符'
  }
  if (form.password.length < 8 || form.password.length > 64) {
    return '密码长度需为 8–64 位'
  }
  if (form.password !== form.confirm) {
    return '两次输入的密码不一致'
  }
  if (!form.joinCode.trim()) {
    return '请输入加入码'
  }
  if (form.email && !form.email.includes('@')) {
    return '邮箱格式不正确'
  }
  return ''
}

function describe(caught: unknown): string {
  if (!(caught instanceof ApiError)) return '无法连接服务，请稍后重试'
  switch (caught.code) {
    case 'INVALID_JOIN_CODE':
      return '加入码不正确，请向管理员确认'
    case 'USERNAME_TAKEN':
      return '该用户名已被占用'
    case 'RATE_LIMITED':
      return '提交过于频繁，请稍后再试'
    case 'VALIDATION_ERROR': {
      const fields = caught.details.fields as Record<string, string> | undefined
      return fields ? Object.values(fields)[0] ?? '请检查填写内容' : '请检查填写内容'
    }
    default:
      return caught.message || '注册失败，请稍后重试'
  }
}

async function submit(): Promise<void> {
  error.value = validate()
  if (error.value) return
  loading.value = true
  try {
    await auth.register({
      username: form.username.trim(),
      nickname: form.nickname.trim(),
      password: form.password,
      joinCode: form.joinCode.trim(),
      email: form.email.trim() || null,
      department: form.department.trim() || null
    })
    submitted.value = true
  } catch (caught) {
    error.value = describe(caught)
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
        <h1>加入团队的<br />协作空间</h1>
        <p>注册需要组织加入码。账号经管理员审核后生效，任务、进度与评论都会归档到统一工作台。</p>
        <div class="auth-mock" aria-hidden="true">
          <div class="auth-mock__col">
            <div class="auth-mock__head"><i style="background: #818cf8" />成员</div>
            <div class="auth-mock__card"><b /><span /></div>
            <div class="auth-mock__card"><b style="width: 60%" /><span style="width: 44%" /></div>
          </div>
          <div class="auth-mock__col">
            <div class="auth-mock__head"><i style="background: #38bdf8" />任务</div>
            <div class="auth-mock__card"><b style="width: 72%" /><span /></div>
            <div class="auth-mock__card"><b style="width: 50%" /><span style="width: 62%" /></div>
          </div>
          <div class="auth-mock__col">
            <div class="auth-mock__head"><i style="background: #34d399" />审核</div>
            <div class="auth-mock__card"><b style="width: 56%" /><span style="width: 40%" /></div>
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
      <div v-if="submitted" class="auth-card">
        <p class="auth-card__eyebrow">Submitted</p>
        <h2>注册已提交</h2>
        <p class="auth-card__lead">
          账号 <b>{{ form.username }}</b> 正在等待管理员审核。审核通过后，使用用户名与密码登录即可。
        </p>
        <div class="auth-actions" style="margin-top: 28px">
          <el-button type="primary" size="large" @click="router.replace({ name: 'login' })">返回登录</el-button>
        </div>
      </div>

      <div v-else class="auth-card auth-card--wide">
        <p class="auth-card__eyebrow">Create account</p>
        <h2>注册成员账号</h2>
        <p class="auth-card__lead">填写组织信息，提交后由管理员审核。</p>
        <ol class="auth-steps">
          <li><span>01</span>填写资料</li>
          <li><span>02</span>管理员审核</li>
          <li><span>03</span>登录工作台</li>
        </ol>

        <form class="auth-form" @submit.prevent="submit">
          <div class="auth-grid-2">
            <el-input v-model="form.username" size="large" placeholder="用户名（登录用）" :prefix-icon="User" />
            <el-input v-model="form.nickname" size="large" placeholder="显示昵称" :prefix-icon="Postcard" />
          </div>
          <div class="auth-grid-2">
            <el-input v-model="form.password" size="large" type="password" placeholder="密码（至少 8 位）" show-password :prefix-icon="Lock" />
            <el-input v-model="form.confirm" size="large" type="password" placeholder="确认密码" show-password />
          </div>
          <el-input v-model="form.joinCode" size="large" placeholder="组织加入码" />
          <div class="auth-grid-2">
            <el-input v-model="form.email" size="large" placeholder="邮箱（选填）" />
            <el-input v-model="form.department" size="large" placeholder="部门（选填）" />
          </div>

          <div v-if="passwordHint" class="form-hint">{{ passwordHint }}</div>
          <div v-if="error" class="auth-error">{{ error }}</div>

          <div class="auth-actions">
            <el-button type="primary" size="large" :loading="loading" native-type="submit">提交注册</el-button>
            <p class="auth-alt">已有账号？<RouterLink :to="{ name: 'login' }">直接登录</RouterLink></p>
          </div>
        </form>
      </div>
    </section>
  </div>
</template>

<style scoped>
.auth-card--wide {
  max-width: 460px;
}

.auth-steps {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin: 0 0 22px;
  padding: 0;
  list-style: none;
}

.auth-steps li {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 12px;
  border: 1px solid var(--nb-border);
  border-radius: var(--nb-radius-md, 10px);
  background: color-mix(in srgb, var(--nb-brand) 4%, var(--nb-surface));
  font-size: 12px;
  color: var(--nb-text-2);
}

.auth-steps span {
  font-family: var(--nb-font-mono);
  font-size: 10px;
  letter-spacing: 0.08em;
  color: var(--nb-brand);
}

.form-hint {
  font-size: 12px;
  color: var(--nb-warning);
}
</style>