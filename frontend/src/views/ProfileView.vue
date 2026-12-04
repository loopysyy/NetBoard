<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Lock, User } from '@element-plus/icons-vue'
import AppHeader from '../components/AppHeader.vue'
import UserAvatar from '../components/UserAvatar.vue'
import { api, ApiError } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { accountStatusMeta, roleLabel } from '../types'

const auth = useAuthStore()
const router = useRouter()

const profile = reactive({
  nickname: '',
  email: '',
  phone: '',
  department: '',
  bio: ''
})

const password = reactive({ current: '', next: '', confirm: '' })

const savingProfile = ref(false)
const savingPassword = ref(false)
const profileError = ref('')
const passwordError = ref('')

watch(
  () => auth.user,
  (user) => {
    if (!user) return
    profile.nickname = user.nickname
    profile.email = user.email ?? ''
    profile.phone = user.phone ?? ''
    profile.department = user.department ?? ''
    profile.bio = user.bio ?? ''
  },
  { immediate: true }
)

const roleText = computed(() => (auth.user ? roleLabel(auth.user.role) : ''))
const statusMeta = computed(() => (auth.user ? accountStatusMeta(auth.user.status) : null))

function formatDateTime(value: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')} ${String(
    date.getHours()
  ).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

async function saveProfile(): Promise<void> {
  profileError.value = ''
  if (profile.nickname.trim().length < 2 || profile.nickname.trim().length > 16) {
    profileError.value = '昵称长度需为 2–16 个字符'
    return
  }
  if ([...profile.bio].length > 200) {
    profileError.value = '个人简介最多 200 个字符'
    return
  }
  savingProfile.value = true
  try {
    await api.profile.update({
      nickname: profile.nickname.trim(),
      email: profile.email.trim() || null,
      phone: profile.phone.trim() || null,
      department: profile.department.trim() || null,
      bio: profile.bio.trim() || null
    })
    await auth.refreshUser()
    ElMessage.success('个人资料已更新')
  } catch (caught) {
    profileError.value = caught instanceof ApiError ? caught.message : '保存失败'
  } finally {
    savingProfile.value = false
  }
}

async function changePassword(): Promise<void> {
  passwordError.value = ''
  if (password.next.length < 8 || password.next.length > 64) {
    passwordError.value = '新密码长度需为 8–64 位'
    return
  }
  if (password.next !== password.confirm) {
    passwordError.value = '两次输入的新密码不一致'
    return
  }
  savingPassword.value = true
  try {
    await api.profile.changePassword(password.current, password.next)
    password.current = ''
    password.next = ''
    password.confirm = ''
    ElMessage.success('密码已修改')
  } catch (caught) {
    passwordError.value = caught instanceof ApiError ? caught.message : '修改失败'
  } finally {
    savingPassword.value = false
  }
}
</script>

<template>
  <div class="page-shell">
    <AppHeader />
    <main class="page-main">
      <button type="button" class="back-link" @click="router.push({ name: 'board' })">
        <el-icon><ArrowLeft /></el-icon> 返回看板
      </button>

      <header class="page-head">
        <div class="page-head__identity">
          <UserAvatar :name="auth.user?.nickname ?? 'U'" size="xl" />
          <div>
            <h1>{{ auth.user?.nickname }}</h1>
            <p>@{{ auth.user?.username }} · {{ roleText }}</p>
          </div>
        </div>
        <span v-if="statusMeta" class="nb-pill" :class="`tone-${statusMeta.tone}`">{{ statusMeta.label }}</span>
      </header>

      <div class="profile-grid">
        <section class="nb-card profile-card">
          <header class="profile-card__head">
            <h2><el-icon><User /></el-icon> 个人资料</h2>
            <span>这些信息会显示在任务负责人和评论区</span>
          </header>
          <form class="profile-form" @submit.prevent="saveProfile">
            <div class="profile-form__grid">
              <div class="field">
                <label>昵称</label>
                <el-input v-model="profile.nickname" maxlength="16" show-word-limit />
              </div>
              <div class="field">
                <label>部门</label>
                <el-input v-model="profile.department" maxlength="40" placeholder="如：研发部" />
              </div>
              <div class="field">
                <label>邮箱</label>
                <el-input v-model="profile.email" maxlength="120" placeholder="name@example.com" />
              </div>
              <div class="field">
                <label>手机号</label>
                <el-input v-model="profile.phone" maxlength="32" placeholder="选填" />
              </div>
            </div>
            <div class="field">
              <label>个人简介</label>
              <el-input v-model="profile.bio" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="一句话介绍你的职责" />
            </div>
            <div v-if="profileError" class="form-error">{{ profileError }}</div>
            <div class="form-actions">
              <el-button type="primary" :loading="savingProfile" native-type="submit">保存资料</el-button>
            </div>
          </form>
        </section>

        <aside class="profile-side">
          <section class="nb-card profile-card">
            <header class="profile-card__head"><h2>账号信息</h2></header>
            <dl class="account-list">
              <div><dt>用户名</dt><dd>{{ auth.user?.username }}</dd></div>
              <div><dt>角色</dt><dd>{{ roleText }}</dd></div>
              <div><dt>账号状态</dt><dd>{{ statusMeta?.label }}</dd></div>
              <div><dt>注册时间</dt><dd>{{ formatDateTime(auth.user?.createdAt ?? null) }}</dd></div>
              <div><dt>最近登录</dt><dd>{{ formatDateTime(auth.user?.lastLoginAt ?? null) }}</dd></div>
            </dl>
          </section>

          <section class="nb-card profile-card">
            <header class="profile-card__head">
              <h2><el-icon><Lock /></el-icon> 修改密码</h2>
            </header>
            <form class="profile-form" @submit.prevent="changePassword">
              <div class="field">
                <label>当前密码</label>
                <el-input v-model="password.current" type="password" show-password />
              </div>
              <div class="field">
                <label>新密码</label>
                <el-input v-model="password.next" type="password" show-password placeholder="至少 8 位" />
              </div>
              <div class="field">
                <label>确认新密码</label>
                <el-input v-model="password.confirm" type="password" show-password />
              </div>
              <div v-if="passwordError" class="form-error">{{ passwordError }}</div>
              <div class="form-actions">
                <el-button :loading="savingPassword" native-type="submit">更新密码</el-button>
              </div>
            </form>
          </section>
        </aside>
      </div>
    </main>
  </div>
</template>

<style scoped>
.profile-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(300px, 1fr);
  gap: 16px;
  align-items: start;
}

.profile-card {
  padding: 20px 22px;
}

.profile-card + .profile-card {
  margin-top: 16px;
}

.profile-card__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.profile-card__head h2 {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 14px;
  font-weight: 700;
}

.profile-card__head span {
  font-size: 11px;
  color: var(--nb-text-3);
}

.profile-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.profile-form__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.field label {
  font-size: 12px;
  font-weight: 600;
  color: var(--nb-text-2);
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 2px;
}

.form-error {
  padding: 8px 11px;
  border-radius: 8px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #b91c1c;
  font-size: 12px;
}

.account-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.account-list div {
  display: flex;
  justify-content: space-between;
  gap: 10px;
}

.account-list dt {
  font-size: 12px;
  color: var(--nb-text-3);
}

.account-list dd {
  font-size: 12px;
  font-weight: 600;
  color: var(--nb-text);
}

@media (max-width: 1080px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
}
</style>