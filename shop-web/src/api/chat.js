import axios from 'axios'
import { TOKEN_KEY } from './request'

// 客服引擎是独立服务，响应为裸 JSON（无 Result 包装），因此单独建实例。
const chatRequest = axios.create({
  baseURL: '/chat-api',
  timeout: 15000
})

// 与业务请求共用 localStorage 中的令牌；有令牌才带，客服服务不解析只透传。
chatRequest.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

export function sendChatMessage(message, context = {}) {
  return chatRequest.post('/message', { message, context }).then((response) => response.data)
}

export function getHotQuestions() {
  return chatRequest.get('/hot').then((response) => response.data?.items || [])
}

export function getChatHealth() {
  return chatRequest.get('/health').then((response) => response.data)
}
