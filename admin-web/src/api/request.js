import axios from 'axios'
import { ElMessage } from 'element-plus'

const TOKEN_KEY = 'admin_token'
const REFRESH_TOKEN_KEY = 'admin_refresh_token'

const request = axios.create({
  baseURL: '/api',
  timeout: 20000
})

request.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// 正在进行中的刷新请求：并发 401 只触发一次 refresh
let refreshing = null

request.interceptors.response.use(
  (response) => {
    const res = response.data
    const silent = response.config && response.config.silent
    if (res && typeof res === 'object' && 'code' in res) {
      if (res.code !== 0) {
        // 后端鉴权失败是 HTTP 200 + body.code（401/403），必须在此分支处理。
        // 访问令牌过期（401）先尝试静默刷新并重放请求，失败再回登录页。
        if (res.code === 401) return retryAfterRefresh(response.config)
        // 限流只提示，不做登出
        if (res.code === 429) {
          if (!silent) ElMessage.error(res.msg || '操作过于频繁，请稍后再试')
          return Promise.reject(new Error(res.msg || '操作过于频繁'))
        }
        if (!silent) ElMessage.error(res.msg || '操作失败')
        return Promise.reject(new Error(res.msg || '操作失败'))
      }
      return res.data
    }
    return res
  },
  (error) => {
    const status = error.response && error.response.status
    const silent = error.config && error.config.silent
    if (status === 401) {
      return retryAfterRefresh(error.config)
    }
    if (status === 403) {
      // 无权限访问，刷新令牌无济于事，直接登出
      handleUnauthorized()
    } else if (status === 429) {
      if (!silent) ElMessage.error('操作过于频繁，请稍后再试')
    } else if (!silent) {
      const data = error.response && error.response.data
      ElMessage.error((data && data.msg) || error.message || '网络异常，请稍后重试')
    }
    return Promise.reject(error)
  }
)

// 收到 401 后：单飞刷新访问令牌，成功后重放原请求一次
function retryAfterRefresh(config) {
  if (!config || config._retried || !localStorage.getItem(REFRESH_TOKEN_KEY)) {
    handleUnauthorized()
    return Promise.reject(new Error('登录已失效'))
  }
  config._retried = true
  if (!refreshing) {
    refreshing = doRefresh().finally(() => {
      refreshing = null
    })
  }
  return refreshing.then(() => request(config))
}

// 用 refresh token 换取新的访问令牌（刻意使用裸 axios，避免刷新失败再进入拦截器造成死循环）
function doRefresh() {
  const refreshToken = localStorage.getItem(REFRESH_TOKEN_KEY)
  return axios
    .post('/api/admin/auth/refresh', { refreshToken })
    .then((res) => {
      const body = res.data
      if (body && body.code === 0 && body.data && body.data.token) {
        localStorage.setItem(TOKEN_KEY, body.data.token)
        return body.data.token
      }
      return Promise.reject(new Error((body && body.msg) || '刷新登录态失败'))
    })
    .catch((err) => {
      handleUnauthorized()
      return Promise.reject(err)
    })
}

// 登录失效：完整清理本地登录态并回到登录页（业务码 401 与 HTTP 401/403 共用）
function handleUnauthorized() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(REFRESH_TOKEN_KEY)
  localStorage.removeItem('admin_info')
  localStorage.removeItem('admin_permissions')
  localStorage.removeItem('admin_menus')
  localStorage.removeItem('admin_super')
  if (!window.location.pathname.startsWith('/login')) {
    window.location.replace('/login')
  }
  ElMessage.error('登录已失效，请重新登录')
}

export { TOKEN_KEY, REFRESH_TOKEN_KEY }
export default request
