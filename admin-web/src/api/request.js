import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({
  baseURL: '/api',
  timeout: 20000
})

request.interceptors.request.use((config) => {
  const token = localStorage.getItem('admin_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

request.interceptors.response.use(
  (response) => {
    const res = response.data
    const silent = response.config && response.config.silent
    if (res && typeof res === 'object' && 'code' in res) {
      if (res.code !== 0) {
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
    if (status === 401 || status === 403) {
      localStorage.removeItem('admin_token')
      localStorage.removeItem('admin_info')
      if (!window.location.pathname.startsWith('/login')) {
        window.location.replace('/login')
      }
      ElMessage.error('登录已失效，请重新登录')
    } else if (!silent) {
      const data = error.response && error.response.data
      ElMessage.error((data && data.msg) || error.message || '网络异常，请稍后重试')
    }
    return Promise.reject(error)
  }
)

export default request
