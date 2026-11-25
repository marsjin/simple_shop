import request from './request'

// 提交订单（支持立即购买与购物车多商品）
export function createOrder(data) {
  return request.post('/orders', data)
}

// 结算预览：校验库存并返回金额
export function previewOrder(data) {
  return request.post('/orders/preview', data)
}

// 订单列表（分页）
export function getOrders(params) {
  return request.get('/orders', { params })
}

// 订单详情
export function getOrder(orderNo) {
  return request.get(`/orders/${orderNo}`)
}

// 取消订单
export function cancelOrder(orderNo, data) {
  return request.post(`/orders/${orderNo}/cancel`, data || {})
}

// 待发货订单申请取消（需店主在后台确认）
export function applyCancel(orderNo, data) {
  return request.post(`/orders/${orderNo}/cancel-request`, data || {})
}

// 上传付款凭证
export function uploadProof(orderNo, data) {
  return request.post(`/orders/${orderNo}/proof`, data)
}

// 通知店主已付款
export function notifyPaid(orderNo) {
  return request.post(`/orders/${orderNo}/notify-paid`)
}

// 确认收货
export function confirmOrder(orderNo) {
  return request.post(`/orders/${orderNo}/confirm-receipt`)
}

// 修改订单收货地址
export function updateOrderAddress(orderNo, data) {
  return request.put(`/orders/${orderNo}/address`, data)
}
