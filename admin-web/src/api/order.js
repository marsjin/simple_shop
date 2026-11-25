import request from './request'

export function listOrders(params) {
  return request.get('/admin/orders', { params })
}

export function getOrderDetail(orderNo) {
  return request.get(`/admin/orders/${encodeURIComponent(orderNo)}`)
}

// 各状态数量，失败时由页面回退为按状态统计
export function getOrderCounts() {
  return request.get('/admin/orders/status-counts', { silent: true })
}

export function confirmPayment(orderNo) {
  return request.post(`/admin/orders/${encodeURIComponent(orderNo)}/confirm-payment`)
}

export function rejectProof(orderNo, reason) {
  return request.post(`/admin/orders/${encodeURIComponent(orderNo)}/reject-proof`, { reason })
}

export function shipOrder(orderNo, data) {
  return request.post(`/admin/orders/${encodeURIComponent(orderNo)}/ship`, data)
}

export function updateTracking(orderNo, data) {
  return request.put(`/admin/orders/${encodeURIComponent(orderNo)}/tracking`, data)
}

export function cancelOrder(orderNo, reason) {
  return request.post(`/admin/orders/${encodeURIComponent(orderNo)}/cancel`, { reason })
}

export function updateAdminRemark(orderNo, adminRemark) {
  return request.put(`/admin/orders/${encodeURIComponent(orderNo)}/remark`, { adminRemark })
}
