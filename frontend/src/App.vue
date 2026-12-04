<script setup lang="ts">
import { watch } from 'vue'
import { RouterView } from 'vue-router'
import { useAuthStore } from './stores/auth'
import { useBoardSocket } from './composables/useBoardSocket'

const auth = useAuthStore()
const socket = useBoardSocket()

watch(
  () => auth.isAuthenticated,
  (authenticated) => {
    if (authenticated) {
      socket.start()
    } else {
      socket.stop()
    }
  },
  { immediate: true }
)
</script>

<template>
  <RouterView />
</template>