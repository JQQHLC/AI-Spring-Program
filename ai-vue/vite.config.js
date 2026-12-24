import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { resolve } from 'path'

// https://vite.dev/config/
// 说明：
//   前端所有请求都以 /api 开头（见 src/utils/request.js 的 baseURL），
//   由 Vite 开发服务器代理到真正的后端。真正决定“连哪个后端”的只有 proxy.target 这一行。
//   默认连本机 IDEA 里跑的 Spring Boot（application.yml 里 server.port=8080）；
//   需要连远程演示环境时用 `npm run dev:remote`（读取 .env.remote）。
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const proxyTarget = env.VITE_PROXY_TARGET || 'http://localhost:8080'

  // 启动时打印一次，方便确认到底连的是哪个后端
  console.log(`\n[vite] 当前模式: ${mode}`)
  console.log(`[vite] /api 代理目标: ${proxyTarget}\n`)

  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@': resolve(__dirname, 'src'),
      },
    },
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target: proxyTarget,
          changeOrigin: true
        },
        // 上传的图片走 /files/**，同样代理到后端；
        // 否则 <img src="/files/..."> 会打到 vite 自己的静态目录，永远 404
        '/files': {
          target: proxyTarget,
          changeOrigin: true
        }
      }
    }
  }
})
