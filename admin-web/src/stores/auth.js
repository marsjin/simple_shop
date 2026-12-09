import { defineStore } from 'pinia'
import { ref } from 'vue'

function readJson(key, fallback) {
  try {
    const value = JSON.parse(localStorage.getItem(key) || 'null')
    return value ?? fallback
  } catch (e) {
    return fallback
  }
}

function readAdmin() {
  return readJson('admin_info', null)
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('admin_token') || '')
  const admin = ref(readAdmin())
  const permissions = ref(readJson('admin_permissions', []))
  const menus = ref(readJson('admin_menus', []))
  const superAdmin = ref(localStorage.getItem('admin_super') === '1')

  function setAuth(newToken, newAdmin, newPermissions, newMenus, isSuperAdmin, newRefreshToken) {
    token.value = newToken || ''
    admin.value = newAdmin || null
    permissions.value = Array.isArray(newPermissions) ? newPermissions : []
    menus.value = Array.isArray(newMenus) ? newMenus : []
    superAdmin.value = Boolean(isSuperAdmin)
    localStorage.setItem('admin_token', token.value)
    localStorage.setItem('admin_refresh_token', newRefreshToken || '')
    localStorage.setItem('admin_info', JSON.stringify(admin.value))
    localStorage.setItem('admin_permissions', JSON.stringify(permissions.value))
    localStorage.setItem('admin_menus', JSON.stringify(menus.value))
    localStorage.setItem('admin_super', superAdmin.value ? '1' : '0')
  }

  function setMenus(list) {
    menus.value = Array.isArray(list) ? list : []
    localStorage.setItem('admin_menus', JSON.stringify(menus.value))
  }

  function hasPermission(code) {
    return superAdmin.value || permissions.value.includes(code)
  }

  function logout() {
    token.value = ''
    admin.value = null
    permissions.value = []
    menus.value = []
    superAdmin.value = false
    localStorage.removeItem('admin_token')
    localStorage.removeItem('admin_refresh_token')
    localStorage.removeItem('admin_info')
    localStorage.removeItem('admin_permissions')
    localStorage.removeItem('admin_menus')
    localStorage.removeItem('admin_super')
  }

  return { token, admin, permissions, menus, superAdmin, setAuth, setMenus, hasPermission, logout }
})
