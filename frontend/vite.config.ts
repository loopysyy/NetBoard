import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const backendTarget = process.env.NETBOARD_BACKEND_URL ?? 'http://127.0.0.1:8081'
const devPort = Number(process.env.NETBOARD_DEV_PORT ?? 5173)

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '127.0.0.1',
    port: devPort,
    strictPort: true,
    watch: {
      // 忽略编辑器原子保存产生的临时目录/文件，避免 Windows 上 fs.watch 命中被锁定的临时文件而崩溃
      ignored: ['**/.*.tmpdir/**', '**/*.tmpdir/**', '**/*.tmp']
    },
    proxy: {
      '/api': { target: backendTarget, changeOrigin: false },
      '/ws': { target: backendTarget, ws: true, changeOrigin: false }
    }
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
    chunkSizeWarningLimit: 1200
  },
  test: {
    environment: 'jsdom',
    globals: true,
    include: ['src/**/*.spec.ts']
  }
})