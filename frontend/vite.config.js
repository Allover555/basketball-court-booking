import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// 后端默认端口 18666，可通过环境变量 VITE_API_TARGET 覆盖
const target = process.env.VITE_API_TARGET || 'http://127.0.0.1:18666'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) }
  },
  server: {
    port: 5199,
    strictPort: true,
    proxy: {
      '/api': { target, changeOrigin: true }
    }
  },
  // 预先打包重依赖，避免开发时首次访问某页才触发重新预构建
  optimizeDeps: {
    include: [
      'vue', 'vue-router', 'pinia', 'axios', 'dayjs', 'dayjs/locale/zh-cn', 'dayjs/plugin/relativeTime', 'dayjs/plugin/isoWeek',
      'element-plus', 'element-plus/es/locale/lang/zh-cn', '@element-plus/icons-vue',
      'echarts', 'three', 'three/examples/jsm/controls/OrbitControls.js', 'gsap', 'qrcode', 'html5-qrcode',
      'canvas-confetti', 'nprogress', '@vueuse/core'
    ]
  },
  build: {
    // 打包产物直接放进后端静态资源目录，java -jar 一个进程即可运行整个系统
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true,
    chunkSizeWarningLimit: 1500,
    rollupOptions: {
      output: {
        manualChunks: {
          echarts: ['echarts'],
          three: ['three'],
          element: ['element-plus'],
          gsap: ['gsap']
        }
      }
    }
  },
  css: {
    preprocessorOptions: {
      scss: { api: 'modern-compiler' }
    }
  }
})
