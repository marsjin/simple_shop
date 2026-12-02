import axios from 'axios'
import { TOKEN_KEY } from './request'

// 客服引擎是独立服务，响应为裸 JSON（无 Result 包装），因此单独建实例。
const chatRequest = axios.create({
  baseURL: '/chat-api',
  timeout: 15000
})

// 生成 16 位链路 ID，供「前端 → 客服 → 后端」三段日志串联。
function makeTraceId() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID().replace(/-/g, '').slice(0, 16)
  }
  return Math.random().toString(16).slice(2).padEnd(16, '0').slice(0, 16)
}

// 与业务请求共用 localStorage 中的令牌；有令牌才带，客服服务不解析只透传。
// 每次请求生成链路 ID 与调用方标识，客服中间件与后端 ApiLogFilter 会透传。
chatRequest.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) config.headers.Authorization = `Bearer ${token}`
  config.headers['X-Trace-Id'] = makeTraceId()
  config.headers['X-Caller'] = 'h5'
  return config
})

export function sendChatMessage(message, context = {}) {
  return chatRequest.post('/message', { message, context }).then((response) => response.data)
}

export function getHotQuestions() {
  // 后端 /hot 返回 {id, question} 对象数组，页面只需要问题文本。
  return chatRequest.get('/hot').then((response) =>
    (response.data?.items || []).map((item) =>
      typeof item === 'string' ? item : (item?.question ?? '')
    ).filter(Boolean)
  )
}

export function getChatHealth() {
  return chatRequest.get('/health').then((response) => response.data)
}
