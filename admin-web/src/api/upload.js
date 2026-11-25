import request from './request'

export async function uploadFile(file) {
  const form = new FormData()
  form.append('file', file)
  const data = await request.post('/upload', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
  if (typeof data === 'string') return data
  return (data && data.url) || ''
}
