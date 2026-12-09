import axios from 'axios'
import { showToast } from 'vant'

const TOKEN_KEY = 'shop_token'
const REFRESH_TOKEN_KEY = 'shop_refresh_token'

const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// 请求携带登录态
request.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// 正在进行中的刷新请求：并发 401 只触发一次 refresh
let refreshing = null

// 统一取 res.data，业务码非 0 视为失败
request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body.code === 'number') {
      if (body.code !== 0) {
        // 访问令牌过期：先尝试静默刷新并重放请求，失败再回登录页
        if (body.code === 401) return retryAfterRefresh(response.config)
        showToast(body.msg || '请求失败')
        return Promise.reject(new Error(body.msg || '请求失败'))
      }
      return body.data
    }
    return body
  },
  (error) => {
    const status = error.response?.status
    if (status === 401) return retryAfterRefresh(error.config)
    const msg = error.response?.data?.msg || (error.code === 'ECONNABORTED' ? '请求超时' : '网络异常')
    showToast(msg)
    return Promise.reject(error)
  }
)

// 收到 401 后：单飞刷新访问令牌，成功后重放原请求一次
function retryAfterRefresh(config) {
  // 已重放过仍 401，或没有刷新令牌，直接登出
  if (!config || config._retried || !localStorage.getItem(REFRESH_TOKEN_KEY)) {
    return handleUnauthorized()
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
    .post('/api/auth/refresh', { refreshToken })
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

// 登录失效：清除本地登录态并回到登录页
function handleUnauthorized() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(REFRESH_TOKEN_KEY)
  localStorage.removeItem('shop_user')
  const current = window.location.pathname + window.location.search
  if (!window.location.pathname.startsWith('/login')) {
    window.location.replace(`/login?redirect=${encodeURIComponent(current)}`)
  }
  return Promise.reject(new Error('未登录'))
}

export { TOKEN_KEY, REFRESH_TOKEN_KEY }
export default request
