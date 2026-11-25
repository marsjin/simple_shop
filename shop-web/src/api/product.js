import request from './request'

// 分类列表
export function getCategories() {
  return request.get('/categories')
}

// 商品列表（分页）
export function getProducts(params) {
  return request.get('/products', { params })
}

// 商品详情
export function getProduct(id) {
  return request.get(`/products/${id}`)
}
