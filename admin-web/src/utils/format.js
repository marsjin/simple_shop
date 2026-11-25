// 金额统一两位小数，时间统一 yyyy-MM-dd HH:mm
export function formatMoney(value) {
  const num = Number(value)
  return `¥${Number.isFinite(num) ? num.toFixed(2) : '0.00'}`
}

export function formatNumber(value) {
  const num = Number(value)
  return Number.isFinite(num) ? num.toFixed(2) : '0.00'
}

export function formatDateTime(value) {
  if (!value) return '-'
  const text = String(value).replace('T', ' ')
  return text.length >= 16 ? text.slice(0, 16) : text
}

export function maskPhone(phone) {
  if (!phone) return '-'
  const text = String(phone)
  if (text.length < 7) return text
  return `${text.slice(0, 3)}****${text.slice(-4)}`
}

export function formatAddress(order) {
  if (!order) return '-'
  const prefix = [order.receiverProvince, order.receiverCity, order.receiverDistrict]
    .filter(Boolean)
    .join('')
  return `${prefix}${order.receiverDetail || ''}` || '-'
}
