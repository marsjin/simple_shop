import request from './request'

// 地址列表
export function getAddresses() {
  return request.get('/addresses')
}

// 地址详情
export function getAddress(id) {
  return request.get(`/addresses/${id}`)
}

// 新增地址
export function createAddress(data) {
  return request.post('/addresses', data)
}

// 编辑地址
export function updateAddress(id, data) {
  return request.put(`/addresses/${id}`, data)
}

// 删除地址
export function removeAddress(id) {
  return request.delete(`/addresses/${id}`)
}

// 设为默认地址
export function setDefaultAddress(id) {
  return request.put(`/addresses/${id}/default`)
}
