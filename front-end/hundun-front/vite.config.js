import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'

// https://vite.dev/config/
export default defineConfig({
  // 单元测试：pnpm test（vitest）。组件测试在 jsdom 里渲染
  test: {
    environment: 'jsdom',
    restoreMocks: true,
  },
  plugins: [
    vue(),
    vueDevTools(),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    },
  },
  server: {
    port: 5577,
    // 开发时前端的 /api 请求转给后端。后端的接口本身就在 /api 下面，所以只转发、不改路径
    proxy: {
      '/api': {
        target: 'http://localhost:5757/',
        changeOrigin: true,
      },
    },
  },
})
