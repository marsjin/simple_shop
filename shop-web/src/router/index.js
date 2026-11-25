import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

const routes = [
  {
    path: '/',
    name: 'home',
    component: () => import('@/views/Home.vue'),
    meta: { showTab: true }
  },
  {
    path: '/product/:id',
    name: 'product',
    component: () => import('@/views/ProductDetail.vue')
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/Login.vue')
  },
  {
    path: '/checkout',
    name: 'checkout',
    component: () => import('@/views/Checkout.vue'),
    meta: { auth: true }
  },
  {
    path: '/pay/:orderNo',
    name: 'pay',
    component: () => import('@/views/Pay.vue'),
    meta: { auth: true }
  },
  {
    path: '/orders',
    name: 'orders',
    component: () => import('@/views/Orders.vue'),
    meta: { auth: true, showTab: true }
  },
  {
    path: '/order/:orderNo',
    name: 'orderDetail',
    component: () => import('@/views/OrderDetail.vue'),
    meta: { auth: true }
  },
  {
    path: '/addresses',
    name: 'addresses',
    component: () => import('@/views/Addresses.vue'),
    meta: { auth: true }
  },
  {
    path: '/address/edit/:id?',
    name: 'addressEdit',
    component: () => import('@/views/AddressEdit.vue'),
    meta: { auth: true }
  },
  {
    path: '/me',
    name: 'me',
    component: () => import('@/views/Me.vue'),
    meta: { auth: true, showTab: true }
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    return savedPosition || { top: 0 }
  }
})

// 登录守卫：未登录进入下单相关页面时带上回跳地址
router.beforeEach((to) => {
  const userStore = useUserStore()
  if (to.meta.auth && !userStore.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  return true
})

export default router
