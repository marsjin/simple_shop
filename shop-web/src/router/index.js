import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { logPageView } from '@/api/log'

const routes = [
  {
    path: '/',
    name: 'home',
    component: () => import('@/views/Home.vue'),
    meta: { showTab: true, title: '首页' }
  },
  {
    path: '/product/:id',
    name: 'product',
    component: () => import('@/views/ProductDetail.vue'),
    meta: { title: '商品详情' }
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/checkout',
    name: 'checkout',
    component: () => import('@/views/Checkout.vue'),
    meta: { auth: true, title: '确认订单' }
  },
  {
    path: '/cart',
    name: 'cart',
    component: () => import('@/views/Cart.vue'),
    meta: { auth: true, showTab: true, title: '购物车' }
  },
  {
    path: '/pay/:orderNo',
    name: 'pay',
    component: () => import('@/views/Pay.vue'),
    meta: { auth: true, title: '订单支付' }
  },
  {
    path: '/orders',
    name: 'orders',
    component: () => import('@/views/Orders.vue'),
    meta: { auth: true, showTab: true, title: '我的订单' }
  },
  {
    path: '/order/:orderNo',
    name: 'orderDetail',
    component: () => import('@/views/OrderDetail.vue'),
    meta: { auth: true, title: '订单详情' }
  },
  {
    path: '/addresses',
    name: 'addresses',
    component: () => import('@/views/Addresses.vue'),
    meta: { auth: true, title: '收货地址' }
  },
  {
    path: '/address/edit/:id?',
    name: 'addressEdit',
    component: () => import('@/views/AddressEdit.vue'),
    meta: { auth: true, title: '编辑地址' }
  },
  {
    path: '/me',
    name: 'me',
    component: () => import('@/views/Me.vue'),
    meta: { auth: true, showTab: true, title: '我的' }
  },
  {
    path: '/chat',
    name: 'chat',
    component: () => import('@/views/Chat.vue'),
    // 不设 auth：运费、登录等公开问题未登录也可咨询，订单类由引擎按令牌过滤
    meta: { title: '智能客服' }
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
router.beforeEach((to, from) => {
  const userStore = useUserStore()
  if (to.meta.auth && !userStore.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  // 记录进入客服页的来源，供客服页返回按钮使用（TabBar 为 replace 进入，无浏览器历史）
  if (to.path === '/chat' && from.path !== '/chat') {
    sessionStorage.setItem('chatFrom', from.fullPath)
  }
  return true
})

router.afterEach((to) => {
  logPageView({
    source: 'FRONTEND',
    path: to.fullPath,
    title: to.meta.title || String(to.name || '')
  }).catch(() => {})
})

export default router
