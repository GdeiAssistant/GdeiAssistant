import axios from 'axios'

const TOKEN_KEY = 'gdei_admin_token'

const http = axios.create({
  baseURL: (typeof import.meta !== 'undefined' && import.meta.env && import.meta.env.VITE_API_BASE_URL) || '',
  timeout: 15000
})

export { http }

function requestError(message, status, code) {
  return Object.assign(new Error(message), { status, code })
}

/** 网络或服务端问题，重试可能成功；其余是明确的拒绝，例如没有后台权限。 */
export function isTemporaryError(err) {
  return !err?.status || err.status === 429 || err.status >= 500 || Number(err.code) >= 50000
}

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (res) => {
    const payload = res.data
    if (payload && typeof payload === 'object' && payload.success === false) {
      return Promise.reject(requestError(payload.message || '操作失败', res.status, payload.code))
    }
    return payload
  },
  (err) => {
    const status = err.response?.status
    const reqUrl = String(err.config?.url || '')
    if (status === 401 && !reqUrl.includes('/api/auth/login')) {
      localStorage.removeItem(TOKEN_KEY)
      if (typeof window !== 'undefined' && window.location.pathname !== '/login') {
        window.location.replace('/login')
      }
      return Promise.reject(requestError('登录状态已失效，请重新登录', status))
    }
    const msg = err.response?.data?.message || (status === 403 ? '当前账号无管理后台访问权限' : '请求失败，请检查网络或服务端状态')
    return Promise.reject(requestError(msg, status, err.response?.data?.code))
  }
)

export function getAdminToken() {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export function setAdminToken(token) {
  localStorage.setItem(TOKEN_KEY, token)
}

export function clearAdminToken() {
  localStorage.removeItem(TOKEN_KEY)
}

export function loginAdmin(username, password) {
  return http.post('/api/auth/login', {
    username,
    password,
    campusCredentialConsent: false
  })
}

export function logoutAdmin() {
  return http.post('/api/auth/logout')
}

export function fetchAdminMe() {
  return http.get('/api/admin/me')
}

export function fetchDashboard() {
  return http.get('/api/admin/dashboard')
}

export function fetchAnnouncements(start = 0, size = 20) {
  return http.get('/api/admin/announcements', { params: { start, size } })
}

export function createAnnouncement(title, content) {
  return http.post('/api/admin/announcements', { title, content })
}

export function fetchFeedbackList(status = '', start = 0, size = 20) {
  return http.get('/api/admin/feedback', {
    params: { status: status || undefined, start, size }
  })
}

export function replyFeedback(id, status, replyContent) {
  return http.post(`/api/admin/feedback/${id}/reply`, { status, replyContent })
}

export function fetchReportList(status = null, start = 0, size = 20) {
  return http.get('/api/admin/reports', {
    params: { status: status === null || status === '' ? undefined : status, start, size }
  })
}

export function handleReport(id, status, actionTaken) {
  return http.post(`/api/admin/reports/${id}/handle`, { status, actionTaken })
}

export function fetchAuditLogs(start = 0, size = 30) {
  return http.get('/api/admin/audit-logs', { params: { start, size } })
}

export function fetchSanctions(username = '', activeOnly = true, start = 0, size = 20) {
  return http.get('/api/admin/users/sanctions', {
    params: { username: username || undefined, activeOnly, start, size }
  })
}

export function sanctionUser(username, sanctionType, reason) {
  return http.post(`/api/admin/users/${encodeURIComponent(username)}/sanction`, {
    sanctionType,
    reason
  })
}

export function unsanctionUser(username) {
  return http.post(`/api/admin/users/${encodeURIComponent(username)}/unsanction`)
}
