export const ORDER_STATUS = [
  { value: 0, label: '待付款' },
  { value: 1, label: '待确认收款' },
  { value: 2, label: '待发货' },
  { value: 3, label: '已发货' },
  { value: 4, label: '已完成' },
  { value: 5, label: '已取消' }
]

export function statusLabel(status) {
  const item = ORDER_STATUS.find((s) => s.value === Number(status))
  return item ? item.label : '未知状态'
}

export function statusClass(status) {
  return `s-${Number(status)}`
}
