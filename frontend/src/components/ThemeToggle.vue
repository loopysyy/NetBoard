<script setup lang="ts">
import { Moon, Sunny } from '@element-plus/icons-vue'
import { isDark, toggleTheme } from '../theme'
</script>

<template>
  <el-tooltip :content="isDark ? '切换到亮色' : '切换到暗色'" placement="bottom">
    <button class="theme-toggle" type="button" aria-label="切换主题" @click="toggleTheme">
      <el-icon :size="17">
        <Sunny v-if="isDark" />
        <Moon v-else />
      </el-icon>
    </button>
  </el-tooltip>
</template>

<style scoped>
.theme-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  border: 1px solid var(--nb-border);
  background: var(--nb-surface);
  color: var(--nb-text-2);
  cursor: pointer;
  transition: all 0.18s ease;
}

.theme-toggle:hover {
  color: var(--nb-brand);
  border-color: var(--nb-brand);
  background: var(--nb-brand-soft);
}
</style>