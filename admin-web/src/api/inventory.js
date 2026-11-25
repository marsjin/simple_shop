import request from './request'

export function listInventories(params) {
  return request.get('/admin/inventories', { params })
}

export function adjustInventory(skuId, data) {
  return request.put(`/admin/inventories/${skuId}/adjust`, data)
}

export function listInventoryLogs(params) {
  return request.get('/admin/inventory-logs', { params })
}
