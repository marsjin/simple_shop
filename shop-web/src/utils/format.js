// 金额、库存、时间等展示工具

export function formatPrice(value) {
  return Number(value || 0).toFixed(2)
}

export function stockText(stock) {
  const n = Number(stock || 0)
  if (n <= 0) return '已售罄'
  if (n <= 10) return `仅剩 ${n} 件`
  return '有货'
}

export function stockClass(stock) {
  const n = Number(stock || 0)
  if (n <= 0) return 'stock--out'
  if (n <= 10) return 'stock--low'
  return 'stock--ok'
}

// 商品图片字段兼容数组 / JSON 字符串
export function parseImages(value) {
  if (!value) return []
  if (Array.isArray(value)) return value.filter(Boolean)
  try {
    const arr = JSON.parse(value)
    return Array.isArray(arr) ? arr.filter(Boolean) : []
  } catch (e) {
    return []
  }
}

// 规格项兼容数组 / JSON 字符串
export function parseSpecOptions(value) {
  if (!value) return []
  if (Array.isArray(value)) return value
  try {
    const arr = JSON.parse(value)
    return Array.isArray(arr) ? arr : []
  } catch (e) {
    return String(value)
      .split(/[,，/]/)
      .map((s) => s.trim())
      .filter(Boolean)
  }
}

// 运费规则文案
export function freightTip(settings) {
  if (!settings) return ''
  const type = Number(settings.freightType ?? 0)
  if (type === 1) return `固定运费 ¥${formatPrice(settings.freightFixed)}`
  if (type === 2) return `满 ¥${formatPrice(settings.freightFreeThreshold)} 包邮`
  return '全店包邮'
}

// 前端按设置预计算运费，最终以下单接口返回为准
export function calcFreight(settings, goodsAmount) {
  if (!settings) return 0
  const type = Number(settings.freightType ?? 0)
  const amount = Number(goodsAmount || 0)
  if (type === 1) return Number(settings.freightFixed || 0)
  if (type === 2) {
    const threshold = Number(settings.freightFreeThreshold || 0)
    return amount >= threshold ? 0 : Number(settings.freightFixed || 0)
  }
  return 0
}

export function maskPhone(phone) {
  const s = String(phone || '')
  return s.length === 11 ? `${s.slice(0, 3)}****${s.slice(7)}` : s
}

export function parseDate(value) {
  if (!value) return null
  if (value instanceof Date) return value
  if (typeof value === 'number') return new Date(value)
  const d = new Date(String(value).replace(/-/g, '/').replace('T', ' '))
  return Number.isNaN(d.getTime()) ? null : d
}

export function formatTime(value) {
  if (!value) return '-'
  const s = String(value).replace('T', ' ')
  return s.length > 16 ? s.slice(0, 16) : s
}

// 订单状态：0待付款 1待确认收款 2待发货 3已发货 4已完成 5已取消
export const ORDER_STATUS = {
  0: '待付款',
  1: '待确认收款',
  2: '待发货',
  3: '已发货',
  4: '已完成',
  5: '已取消'
}

export function statusText(status) {
  return ORDER_STATUS[Number(status)] || '未知状态'
}

export async function copyText(text) {
  const value = String(text || '')
  try {
    await navigator.clipboard.writeText(value)
  } catch (e) {
    const el = document.createElement('textarea')
    el.value = value
    el.style.position = 'fixed'
    el.style.opacity = '0'
    document.body.appendChild(el)
    el.select()
    document.execCommand('copy')
    document.body.removeChild(el)
  }
}
