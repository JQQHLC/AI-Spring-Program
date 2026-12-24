import axios from 'axios'
import { ElMessage } from 'element-plus'

// 创建axios实例
// baseURL 用相对路径 /api：开发时由 vite 代理转发（见 vite.config.js），
// 生产部署时由 nginx 之类的反向代理转发，前端代码不用改。
const service = axios.create({
  baseURL: '/api', // 请求的前缀
  timeout: 15000, // 请求的超时时间（AI 对话可能较慢，别再是 5s）
})

// 这些业务码代表“未登录/登录失效”，需要清掉本地登录态并回登录页
const UNAUTHORIZED_CODES = ['401', 'A0230', 'A0231', 'A0300', 'A0301']

const clearLoginState = () => {
  localStorage.removeItem('token')
  localStorage.removeItem('userInfo')
}

const goLogin = () => {
  clearLoginState()
  // 已经在登录页就别再跳，避免死循环
  if (!window.location.pathname.startsWith('/auth')) {
    window.location.href = '/auth/login'
  }
}

// 请求拦截器
service.interceptors.request.use(
  (config) => {
    // 后端 JwtTokenUtil 读的是名为 token 的请求头
    const token = localStorage.getItem('token')
    if (token) {
      config.headers['token'] = token
    }
    return config
  },
  (error) => {
    return Promise.reject(error)
  }
)

// 响应拦截器
service.interceptors.response.use(
  (response) => {
    const { data, config } = response

    // 不是统一响应结构（比如直接返回文件流/纯文本），原样返回
    if (!data || typeof data !== 'object' || !('code' in data)) {
      return data
    }

    // 业务成功：把 data 解包出去，调用方直接拿业务数据
    if (String(data.code) === '200') {
      return data.data
    }

    // 业务失败：统一提示 + 抛出，避免调用方以为成功
    const msg = data.msg || data.message || '请求失败'
    // 参数校验的详细原因在 data 里（例如“用户名只能包含字母和数字”）；
    // 只对 400 参数错误追加，系统错误/数据库异常不要暴露给用户
    const detail = String(data.code) === '400' && typeof data.data === 'string' && data.data.trim()
      ? `：${data.data.trim().slice(0, 80)}`
      : ''
    const fullMsg = msg + detail

    if (UNAUTHORIZED_CODES.includes(String(data.code))) {
      ElMessage.error(fullMsg)
      goLogin()
      return Promise.reject(new Error(fullMsg))
    }

    // 统一提示。登录失败也要给反馈，否则用户会以为“点了没反应”
    ElMessage.error(fullMsg)
    return Promise.reject(new Error(fullMsg))
  },
  (error) => {
    // 网络层错误：后端没启动、代理转发失败、超时等
    const status = error?.response?.status
    let msg = '网络异常，请稍后重试'

    if (!error.response) {
      msg = '连不上后端：请确认 IDEA 里的 Spring Boot 已启动（8080），且 vite 代理指向它'
    } else if (status === 404) {
      msg = '接口不存在：后端还没实现这个接口'
    } else if (status === 502 || status === 504) {
      msg = '代理转发失败：后端服务没起来或端口不对'
    } else if (status === 401) {
      msg = '登录已失效，请重新登录'
      goLogin()
    } else if (status === 403) {
      msg = '没有权限访问该接口'
    } else if (status >= 500) {
      msg = '服务器内部错误，请看后端控制台日志'
    }

    ElMessage.error(msg)
    return Promise.reject(error)
  }
)

export default service
