import axios from 'axios'
import { showToast } from 'vant'

const TOKEN_KEY = 'shop_token'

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

// 统一取 res.data，业务码非 0 视为失败
request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body.code === 'number') {
      if (body.code !== 0) {
        if (body.code === 401) return handleUnauthorized()
        showToast(body.msg || '请求失败')
        return Promise.reject(new Error(body.msg || '请求失败'))
      }
      return body.data
    }
    return body
  },
  (error) => {
    const status = error.response?.status
    if (status === 401) return handleUnauthorized()
    const msg = error.response?.data?.msg || (error.code === 'ECONNABORTED' ? '请求超时' : '网络异常')
    showToast(msg)
    return Promise.reject(error)
  }
)

// 登录失效：清除本地登录态并回到登录页
function handleUnauthorized() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem('shop_user')
  const current = window.location.pathname + window.location.search
  if (!window.location.pathname.startsWith('/login')) {
    window.location.replace(`/login?redirect=${encodeURIComponent(current)}`)
  }
  return Promise.reject(new Error('未登录'))
}

export { TOKEN_KEY }
export default request
