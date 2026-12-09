import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { TOKEN_KEY, REFRESH_TOKEN_KEY } from '@/api/request'

const USER_KEY = 'shop_user'

// 登录态：token 与用户信息持久化到 localStorage
export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) || '')
  const user = ref(readUser())

  const isLoggedIn = computed(() => Boolean(token.value))

  function readUser() {
    try {
      return JSON.parse(localStorage.getItem(USER_KEY) || 'null')
    } catch (e) {
      return null
    }
  }

  function setLogin(data) {
    token.value = data.token || ''
    user.value = data.user || null
    localStorage.setItem(TOKEN_KEY, token.value)
    localStorage.setItem(REFRESH_TOKEN_KEY, data.refreshToken || '')
    localStorage.setItem(USER_KEY, JSON.stringify(user.value))
  }

  function logout() {
    token.value = ''
    user.value = null
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(REFRESH_TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  }

  return { token, user, isLoggedIn, setLogin, logout }
})
