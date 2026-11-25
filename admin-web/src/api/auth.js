import request from './request'

export function loginApi(data) {
  return request.post('/admin/auth/login', data)
}
