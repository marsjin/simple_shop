import request from './request'

// 页面上报访问日志（source: FRONTEND / ADMIN）
export function logPageView(data) {
  return request.post('/logs/page-view', data)
}
