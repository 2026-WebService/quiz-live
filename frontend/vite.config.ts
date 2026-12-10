import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  // sockjs-client가 Node 전역 변수 global을 참조하므로 브라우저의 globalThis로 연결한다
  define: { global: 'globalThis' },
  server: {
    proxy: {
      '/api': { target: 'http://localhost:50202', changeOrigin: true },
      '/ws': { target: 'http://localhost:50202', changeOrigin: true, ws: true },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
  },
})
