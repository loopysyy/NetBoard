<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Lock, Refresh } from '@element-plus/icons-vue'
import { api } from '../../api/client'
import type { AdminSettings } from '../../types'

const settings = ref<AdminSettings | null>(null)
const loading = ref(true)

onMounted(load)

async function load(): Promise<void> {
  loading.value = true
  try {
    settings.value = await api.admin.settings()
  } catch {
    ElMessage.error('无法加载系统设置')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="admin-page">
    <header class="admin-page__head">
      <div>
        <h1>系统设置</h1>
        <p>部署级配置由环境变量与配置文件决定，管理端只读展示。</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <div v-if="settings" class="settings-grid">
      <section class="nb-card panel">
        <header class="panel__head">
          <h2>看板</h2>
          <span class="nb-pill tone-low">只读</span>
        </header>
        <dl class="kv">
          <div><dt>看板名称</dt><dd>{{ settings.boardName }}</dd></div>
          <div><dt>加入码</dt><dd class="mono">{{ settings.joinCodeMasked }}</dd></div>
          <div><dt>服务端口</dt><dd>{{ settings.serverPort }}</dd></div>
          <div><dt>数据库</dt><dd>{{ settings.database }}</dd></div>
          <div><dt>版本</dt><dd>v{{ settings.version }}</dd></div>
        </dl>
      </section>

      <section class="nb-card panel">
        <header class="panel__head">
          <h2>容量与限制</h2>
        </header>
        <dl class="kv">
          <div><dt>任务上限</dt><dd>{{ settings.maxTasks }} 条</dd></div>
          <div><dt>登录会话上限</dt><dd>{{ settings.maxSessions }}</dd></div>
          <div><dt>WebSocket 连接上限</dt><dd>{{ settings.maxWs }}</dd></div>
          <div><dt>单任务评论上限</dt><dd>{{ settings.maxComments }}</dd></div>
        </dl>
      </section>

      <section class="nb-card panel panel--wide">
        <header class="panel__head">
          <h2>安全与网络</h2>
        </header>
        <dl class="kv">
          <div>
            <dt>允许的来源</dt>
            <dd class="origins">
              <code v-for="origin in settings.allowedOrigins" :key="origin">{{ origin }}</code>
            </dd>
          </div>
        </dl>
        <div class="note">
          <el-icon><Lock /></el-icon>
          <p>
            加入码、数据库口令与管理员初始口令仅从环境变量读取，不会写入仓库或下发给前端。修改后需重启后端生效。
          </p>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.settings-grid {
  margin-top: 18px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  align-items: start;
}

.panel {
  padding: 18px 20px;
}

.panel--wide {
  grid-column: 1 / -1;
}

.panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.panel__head h2 {
  font-size: 13.5px;
  font-weight: 700;
}

.kv {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.kv div {
  display: flex;
  justify-content: space-between;
  gap: 16px;
}

.kv dt {
  font-size: 12px;
  color: var(--nb-text-3);
  flex: none;
}

.kv dd {
  font-size: 12px;
  font-weight: 600;
  color: var(--nb-text);
  text-align: right;
}

.mono {
  font-family: var(--nb-font-mono);
  letter-spacing: 0.04em;
}

.origins {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  justify-content: flex-end;
}

.origins code {
  padding: 2px 7px;
  border-radius: 6px;
  background: var(--nb-surface-2);
  border: 1px solid var(--nb-border);
  font-size: 10.5px;
  font-weight: 500;
  color: var(--nb-text-2);
}

.note {
  margin-top: 14px;
  display: flex;
  gap: 9px;
  padding: 11px 13px;
  border-radius: 10px;
  background: var(--nb-surface-2);
  color: var(--nb-text-3);
}

.note p {
  font-size: 11.5px;
  line-height: 1.65;
}
</style>