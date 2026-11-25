import request from './request'

// 店铺公开设置（店名、运费规则、收款码、客服等）
export function getPublicSettings() {
  return request.get('/settings/public')
}
