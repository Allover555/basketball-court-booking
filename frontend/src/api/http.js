import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { useAuthStore } from '@/stores/auth'

const http = axios.create({ baseURL: '/api', timeout: 15000 })

http.interceptors.request.use((config) => {
  const auth = useAuthStore()
  if (auth.token) config.headers.Authorization = `Bearer ${auth.token}`
  return config
})

/**
 * 统一处理后端 Result：code === 200 时直接返回 data；
 * 其它情况弹出后端给的提示并 reject，调用方需要时可通过 { silent: true } 关闭弹窗。
 */
http.interceptors.response.use(
  (resp) => {
    const body = resp.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 200) return body.data
      return handleError(body.code, body.msg, resp.config)
    }
    return body
  },
  (err) => {
    const body = err.response?.data
    if (body && typeof body === 'object' && 'code' in body) {
      return handleError(body.code, body.msg, err.config)
    }
    const msg = err.code === 'ECONNABORTED' ? '请求超时，请检查网络' : '无法连接服务器，请确认后端已启动'
    if (!err.config?.silent) ElMessage.error(msg)
    return Promise.reject(new ApiError(0, msg))
  }
)

export class ApiError extends Error {
  constructor(code, msg) {
    super(msg)
    this.code = code
  }
}

function handleError(code, msg, config = {}) {
  if (code === 401) {
    const auth = useAuthStore()
    const hadToken = !!auth.token
    auth.clear()
    const current = router.currentRoute.value
    if (current.meta?.auth || current.meta?.admin) {
      router.replace({ name: 'login', query: { redirect: current.fullPath } })
    }
    if (hadToken && !config.silent) ElMessage.warning(msg || '登录已过期，请重新登录')
  } else if (!config.silent) {
    ElMessage.error(msg || '操作失败')
  }
  return Promise.reject(new ApiError(code, msg))
}

export default http
