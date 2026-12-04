<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    name: string
    size?: 'sm' | 'md' | 'lg' | 'xl'
    square?: boolean
  }>(),
  { size: 'md', square: true }
)

const PALETTE = [
  'linear-gradient(135deg,#6366f1,#4338ca)',
  'linear-gradient(135deg,#0ea5e9,#0369a1)',
  'linear-gradient(135deg,#10b981,#047857)',
  'linear-gradient(135deg,#f59e0b,#b45309)',
  'linear-gradient(135deg,#ec4899,#be185d)',
  'linear-gradient(135deg,#8b5cf6,#6d28d9)'
]

const initial = computed(() => (props.name || '?').trim().slice(0, 1).toUpperCase())

const color = computed(() => {
  let hash = 0
  for (const char of props.name || '?') {
    hash = (hash * 31 + char.codePointAt(0)!) % 100000
  }
  return PALETTE[hash % PALETTE.length]
})

const style = computed(() => ({
  background: color.value,
  borderRadius: props.square ? undefined : '999px'
}))
</script>

<template>
  <span class="nb-avatar" :class="[`nb-avatar--${size}`, { 'is-round': !square }]" :style="style" :title="name">
    {{ initial }}
  </span>
</template>

<style scoped>
.is-round {
  border-radius: 999px !important;
}
</style>