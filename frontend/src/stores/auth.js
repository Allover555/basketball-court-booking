import { defineStore } from 'pinia'
import { authApi, userApi } from '@/api'

const TOKEN_KEY = 'hoops_token'
const USER_KEY = 'hoops_user'

function readUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY) || 'null')
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: readUser(),
    creditLevel: ''
  }),
  getters: {
    isLogin: (s) => !!s.token && !!s.user,
    isAdmin: (s) => s.user?.role === 'ADMIN'
  },
  actions: {
    setSession({ token, user }) {
      this.token = token
      this.user = user
      localStorage.setItem(TOKEN_KEY, token)
      localStorage.setItem(USER_KEY, JSON.stringify(user))
    },
    setUser(user) {
      this.user = user
      localStorage.setItem(USER_KEY, JSON.stringify(user))
    },
    async login(form) {
      const data = await authApi.login(form)
      this.setSession(data)
      return data.user
    },
    async register(form) {
      const data = await authApi.register(form)
      this.setSession(data)
      return data.user
    },
    /** 刷新余额、信用分等最新信息 */
    async refresh() {
      if (!this.token) return null
      const data = await userApi.me()
      this.setUser(data.user)
      this.creditLevel = data.creditLevel
      return data.user
    },
    clear() {
      this.token = ''
      this.user = null
      this.creditLevel = ''
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
    },
    logout() {
      this.clear()
    }
  }
})
