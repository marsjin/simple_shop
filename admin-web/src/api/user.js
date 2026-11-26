import request from './request'

export function listUsers(params) {
  return request.get('/admin/users', { params })
}

export function getUserDetail(id) {
  return request.get(`/admin/users/${id}`)
}

export function updateUser(id, data) {
  return request.put(`/admin/users/${id}`, data)
}
