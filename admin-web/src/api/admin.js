import request from './request'

export function listAdmins(params) {
  return request.get('/admin/admins', { params })
}

export function createAdmin(data) {
  return request.post('/admin/admins', data)
}

export function updateAdmin(id, data) {
  return request.put(`/admin/admins/${id}`, data)
}

export function deleteAdmin(id) {
  return request.delete(`/admin/admins/${id}`)
}

export function listRoles() {
  return request.get('/admin/roles')
}

export function createRole(data) {
  return request.post('/admin/roles', data)
}

export function updateRole(id, data) {
  return request.put(`/admin/roles/${id}`, data)
}

export function deleteRole(id) {
  return request.delete(`/admin/roles/${id}`)
}

export function listMenus() {
  return request.get('/admin/menus')
}

export function getMyMenus() {
  return request.get('/admin/me/menus')
}

export function createMenu(data) {
  return request.post('/admin/menus', data)
}

export function updateMenu(id, data) {
  return request.put(`/admin/menus/${id}`, data)
}

export function deleteMenu(id) {
  return request.delete(`/admin/menus/${id}`)
}
