import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { get, http, post, normalizeError, RequestError } from '../api/client'

export type Kind = 'ADMIN' | 'TEACHER' | 'STUDENT'
export interface Menu {
  code: string
  name: string
  route: string
}
export interface Profile {
  id: string
  displayName: string
  account: string
  studentNo?: string
  role: string
  kind: Kind
  institution: string
  grants: string[]
  menus: Menu[]
}
interface Ticket {
  accessToken: string
  refreshToken: string
  expiresAt: string
}
const KEY = 'ie:auth'
const saved = sessionStorage.getItem(KEY)
let ticket: Ticket | null = saved ? JSON.parse(saved) : null
let refreshing: Promise<void> | null = null

function store(value: Ticket | null) {
  ticket = value
  if (value) sessionStorage.setItem(KEY, JSON.stringify(value))
  else sessionStorage.removeItem(KEY)
}
function refresh() {
  if (!ticket) return Promise.reject(new RequestError('请重新登录', 'UNAUTHENTICATED'))
  if (!refreshing) {
    const prior = ticket
    refreshing = post<Ticket>('/auth/refresh', { refreshToken: prior.refreshToken })
      .then((next) => {
        if (ticket === prior) store(next)
      })
      .catch((e) => {
        if (normalizeError(e).code === 'UNAUTHENTICATED' && ticket === prior) useAuth().clear(false)
        throw e
      })
      .finally(() => {
        refreshing = null
      })
  }
  return refreshing
}

const anonymous = new Set(['/health', '/auth/login', '/auth/refresh'])
http.interceptors.request.use(async (cfg) => {
  if (ticket && !anonymous.has(cfg.url || '')) {
    if (Date.parse(ticket.expiresAt) - Date.now() < 45000) await refresh()
    if (ticket) cfg.headers.Authorization = 'Bearer ' + ticket.accessToken
  }
  return cfg
})
http.interceptors.response.use(
  (res) => res,
  async (e) => {
    const error = normalizeError(e)
    const cfg = e?.config
    if (
      error.code === 'UNAUTHENTICATED' &&
      cfg &&
      !anonymous.has(cfg.url) &&
      ticket &&
      !cfg.retried
    ) {
      cfg.retried = true
      await refresh()
      return http.request(cfg)
    }
    throw error
  },
)

export const useAuth = defineStore('auth', () => {
  const profile = ref<Profile | null>(null)
  const unavailable = ref('')
  const ready = ref(!ticket)
  const has = (code: string) => !!profile.value?.grants.includes(code)
  const home = computed(() => profile.value?.menus[0]?.route || '/profile')
  function clear(manual: boolean) {
    if (manual) {
      for (const key of Object.keys(sessionStorage))
        if (key.startsWith('ie:')) sessionStorage.removeItem(key)
    }
    store(null)
    profile.value = null
    unavailable.value = ''
  }
  async function restore() {
    unavailable.value = ''
    if (!ticket) {
      ready.value = true
      return
    }
    ready.value = false
    try {
      profile.value = await get<Profile>('/auth/me')
    } catch (e) {
      const error = normalizeError(e)
      if (error.code === 'UNAUTHENTICATED') clear(false)
      else unavailable.value = error.message
    } finally {
      ready.value = true
    }
  }
  async function login(account: string, password: string) {
    store(await post<Ticket>('/auth/login', { account, password }))
    await restore()
    if (!profile.value) throw new RequestError(unavailable.value || '无法读取账号信息', 'PROFILE')
  }
  async function logout() {
    try {
      if (ticket) await post('/auth/logout')
    } finally {
      clear(true)
    }
  }
  return { profile, ready, unavailable, has, home, restore, login, logout, clear }
})
