import { defineStore } from 'pinia'
import { ref } from 'vue'

function readAdmin() {
  try {
    return JSON.parse(localStorage.getItem('admin_info')) || null
  } catch (e) {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('admin_token') || '')
  const admin = ref(readAdmin())

  function setAuth(newToken, newAdmin) {
    token.value = newToken || ''
    admin.value = newAdmin || null
    localStorage.setItem('admin_token', token.value)
    localStorage.setItem('admin_info', JSON.stringify(admin.value))
  }

  function logout() {
    token.value = ''
    admin.value = null
    localStorage.removeItem('admin_token')
    localStorage.removeItem('admin_info')
  }

  return { token, admin, setAuth, logout }
})
