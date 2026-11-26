import { createRouter, createWebHistory } from 'vue-router'
import { logPageView } from '@/api/log'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/',
    component: () => import('@/layout/Layout.vue'),
    redirect: '/products',
    children: [
      {
        path: 'products',
        name: 'products',
        component: () => import('@/views/Products.vue'),
        meta: { title: '商品管理' }
      },
      {
        path: 'categories',
        name: 'categories',
        component: () => import('@/views/Categories.vue'),
        meta: { title: '分类管理' }
      },
      {
        path: 'orders',
        name: 'orders',
        component: () => import('@/views/Orders.vue'),
        meta: { title: '订单管理' }
      },
      {
        path: 'users',
        name: 'users',
        component: () => import('@/views/Users.vue'),
        meta: { title: '用户管理' }
      },
      {
        path: 'inventories',
        name: 'inventories',
        component: () => import('@/views/Inventories.vue'),
        meta: { title: '库存管理' }
      },
      {
        path: 'admins',
        name: 'admins',
        component: () => import('@/views/Admins.vue'),
        meta: { title: '账号管理' }
      },
      {
        path: 'roles',
        name: 'roles',
        component: () => import('@/views/Roles.vue'),
        meta: { title: '角色权限' }
      },
      {
        path: 'menus',
        name: 'menus',
        component: () => import('@/views/Menus.vue'),
        meta: { title: '菜单维护' }
      },
      {
        path: 'settings',
        name: 'settings',
        component: () => import('@/views/Settings.vue'),
        meta: { title: '店铺设置' }
      },
      {
        path: 'access-logs',
        name: 'accessLogs',
        component: () => import('@/views/AccessLogs.vue'),
        meta: { title: '访问日志' }
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/products' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

function collectPaths(menus, result = []) {
  ;(menus || []).forEach((menu) => {
    if (menu.path) result.push(menu.path)
    if (menu.children && menu.children.length) collectPaths(menu.children, result)
  })
  return result
}

function readMenus() {
  try {
    return JSON.parse(localStorage.getItem('admin_menus') || '[]')
  } catch (e) {
    return []
  }
}

router.beforeEach((to) => {
  const token = localStorage.getItem('admin_token')
  const paths = collectPaths(readMenus())
  const home = paths[0] || '/products'
  if (to.path !== '/login' && !token) {
    return { path: '/login', query: to.fullPath !== '/' ? { redirect: to.fullPath } : {} }
  }
  if (to.path === '/login' && token) {
    return home
  }
  if (to.path !== '/login' && token && paths.length && !paths.includes(to.path)) {
    return home
  }
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} - 极简商城管理后台` : '极简商城管理后台'
  if (to.path !== '/login') {
    logPageView({
      source: 'ADMIN',
      path: to.fullPath,
      title: to.meta.title || ''
    }).catch(() => {})
  }
})

export default router
