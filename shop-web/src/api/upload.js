import request from './request'

// 上传图片（付款凭证等），返回图片地址
export function uploadImage(file) {
  const form = new FormData()
  form.append('file', file)
  return request.post('/upload', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}
