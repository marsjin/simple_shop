import request from './request'

// 查询访问日志
export function listAccessLogs(params) {
  return request.get('/admin/access-logs', { params })
}

// 后台上报页面访问日志
export function logPageView(data) {
  return request.post('/logs/page-view', data)
}
