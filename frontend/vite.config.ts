import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '127.0.0.1',
    strictPort: true,
    proxy: {
      '/api': { target: process.env.BACKEND_URL || 'http://127.0.0.1:8080', ws: true },
    },
  },
  test: { pool: 'threads', include: ['src/**/*.spec.ts'] },
})
