<template>
  <el-container class="layout">
    <el-aside width="200px" class="aside">
      <div class="logo">极简商城</div>
      <el-menu
        :default-active="activeMenu"
        router
        background-color="#1f2d3d"
        text-color="#c0c4cc"
        active-text-color="#409eff"
        class="side-menu"
      >
        <template v-for="item in menus" :key="item.id || item.path">
          <el-sub-menu v-if="item.children && item.children.length" :index="item.path || String(item.id)">
            <template #title>
              <el-icon><component :is="iconOf(item)" /></el-icon>
              <span>{{ item.name }}</span>
            </template>
            <el-menu-item v-for="child in item.children" :key="child.id || child.path" :index="child.path">
              <el-icon><component :is="iconOf(child)" /></el-icon>
              <span>{{ child.name }}</span>
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="item.path">
            <el-icon><component :is="iconOf(item)" /></el-icon>
            <span>{{ item.name }}</span>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <div class="header-title">{{ pageTitle }}</div>
        <div class="header-right">
          <span class="admin-name">{{ adminName }}</span>
          <el-button link type="primary" @click="handleLogout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Avatar,
  Box,
  Document,
  Goods,
  Key,
  Menu,
  Operation,
  Setting,
  Tickets,
  User
} from '@element-plus/icons-vue'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const iconMap = {
  product: Goods,
  category: Menu,
  order: Tickets,
  user: User,
  setting: Setting,
  log: Document,
  inventory: Box,
  admin: Avatar,
  role: Key
}

// 菜单表中的 icon 字段（Element Plus 图标名）→ 组件
const iconByName = {
  Goods,
  Menu,
  Tickets,
  User,
  Box,
  Setting,
  Document,
  Avatar,
  Key,
  Operation
}

const fallbackMenus = [
  { id: 'product', name: '商品管理', path: '/products', permission: 'product' },
  { id: 'category', name: '分类管理', path: '/categories', permission: 'category' },
  { id: 'order', name: '订单管理', path: '/orders', permission: 'order' },
  { id: 'user', name: '用户管理', path: '/users', permission: 'user' },
  { id: 'inventory', name: '库存管理', path: '/inventories', permission: 'inventory' },
  { id: 'setting', name: '店铺设置', path: '/settings', permission: 'setting' },
  { id: 'log', name: '访问日志', path: '/access-logs', permission: 'log' },
  { id: 'admin', name: '账号管理', path: '/admins', permission: 'admin' },
  { id: 'role', name: '角色权限', path: '/roles', permission: 'role' },
  { id: 'menu', name: '菜单维护', path: '/menus', permission: 'role' }
]

const menus = computed(() => (authStore.menus.length ? authStore.menus : fallbackMenus))
const activeMenu = computed(() => route.path)
const pageTitle = computed(() => route.meta.title || '管理后台')
const adminName = computed(() => {
  const admin = authStore.admin
  return (admin && (admin.name || admin.username)) || '管理员'
})

function iconOf(item) {
  if (item.icon && iconByName[item.icon]) {
    return iconByName[item.icon]
  }
  return iconMap[item.permission] || Menu
}

function handleLogout() {
  ElMessageBox.confirm('确定退出登录吗？', '提示', {
    type: 'warning',
    confirmButtonText: '退出',
    cancelButtonText: '取消'
  })
    .then(() => {
      authStore.logout()
      router.replace('/login')
    })
    .catch(() => {})
}
</script>

<style scoped>
.layout {
  height: 100%;
}

.aside {
  background: #1f2d3d;
  display: flex;
  flex-direction: column;
}

.logo {
  height: 60px;
  line-height: 60px;
  text-align: center;
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 2px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.side-menu {
  border-right: none;
  flex: 1;
}

.header {
  height: 60px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}

.header-title {
  font-size: 16px;
  font-weight: 600;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.admin-name {
  font-size: 14px;
  color: #606266;
}

.main {
  padding: 0;
  background: #f4f6f9;
  overflow-y: auto;
}
</style>
