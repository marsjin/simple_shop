import request from './request'

// 获取短信验证码（开发环境直接返回验证码）
export function sendCode(phone) {
  return request.post('/auth/code', { phone })
}

// 手机号 + 验证码登录
export function login(data) {
  return request.post('/auth/login', data)
}

// 当前登录用户
export function getProfile() {
  return request.get('/user/profile')
}
