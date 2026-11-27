import http from './http'

// An uncertain network result must retry the same intent, even after a page reload.
function newRequestId() {
  if (globalThis.crypto.randomUUID) return globalThis.crypto.randomUUID()
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 15) | 64
  bytes[8] = (bytes[8] & 63) | 128
  const hex = Array.from(bytes, (n) => n.toString(16).padStart(2, '0')).join('')
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-')
}
async function moneyPost(url, data = null) {
  const actor = JSON.parse(localStorage.getItem('hoops_user') || '{}')?.id
  const intent = 'hoops:pending:' + actor + ':' + url + ':' + JSON.stringify(data)
  const key = sessionStorage.getItem(intent) || newRequestId()
  sessionStorage.setItem(intent, key)
  const release = () => {
    if (sessionStorage.getItem(intent) === key) sessionStorage.removeItem(intent)
  }
  try {
    const result = await http.post(url, data, {
      headers: { 'Idempotency-Key': key, 'X-Request-Time': String(Math.floor(Date.now() / 1000)) },
    })
    release()
    return result
  } catch (e) {
    if (e.code > 0 && e.code < 500) release()
    throw e
  }
}

// ---- 认证
export const authApi = {
  login: (data) => http.post('/auth/login', data),
  register: (data) => http.post('/auth/register', data),
}

// ---- 公开（游客可用，登录后带 token 会识别“我的预约”）
export const publicApi = {
  stats: () => http.get('/public/stats'),
  rules: () => http.get('/public/rules'),
  courts: (type) => http.get('/public/courts', { params: { type } }),
  court: (id) => http.get(`/public/courts/${id}`),
  courtReviews: (id, page = 1, size = 10) =>
    http.get(`/public/courts/${id}/reviews`, { params: { page, size } }),
  courtAvailability: (id, days = 8) => http.get(`/public/courts/${id}/availability`, { params: { days } }),
  latestReviews: (size = 8) => http.get('/public/reviews/latest', { params: { size } }),
  schedule: (date) => http.get('/public/schedule', { params: { date } }),
  notices: () => http.get('/public/notices'),
}

// ---- 用户
export const userApi = {
  me: () => http.get('/user/me'),
  updateProfile: (data) => http.put('/user/profile', data),
  changePassword: (data) => http.put('/user/password', data),
  recharge: (amount) => moneyPost('/user/recharge', { amount }),
  walletLogs: (page = 1, size = 10) => http.get('/user/wallet-logs', { params: { page, size } }),
  creditLogs: (page = 1, size = 10) => http.get('/user/credit-logs', { params: { page, size } }),
}

// ---- 预约
export const bookingApi = {
  create: (data) => moneyPost('/bookings', data),
  mine: (params) => http.get('/bookings', { params }),
  detail: (id) => http.get(`/bookings/${id}`),
  cancel: (id) => moneyPost(`/bookings/${id}/cancel`),
  scanCheckin: (content) => http.post('/bookings/scan-checkin', { content }),
  review: (data) => http.post('/bookings/review', data),
  myStats: () => http.get('/bookings/my-stats'),
}

// ---- 管理端
export const adminApi = {
  dashboard: (days = 30) => http.get('/admin/dashboard', { params: { days } }),

  courts: () => http.get('/admin/courts'),
  addCourt: (data) => http.post('/admin/courts', data),
  updateCourt: (id, data) => http.put(`/admin/courts/${id}`, data),
  checkinQr: (id) => http.get(`/admin/courts/${id}/checkin-qr`, { silent: true }),

  bookings: (params) => http.get('/admin/bookings', { params }),
  booking: (id) => http.get(`/admin/bookings/${id}`),
  schedule: (date) => http.get('/admin/schedule', { params: { date } }),
  cancelBooking: (id) => moneyPost(`/admin/bookings/${id}/cancel`),
  checkin: (code) => http.post('/admin/checkin', { code }),
  settle: () => http.post('/admin/settle'),

  users: (params) => http.get('/admin/users', { params }),
  user: (id) => http.get(`/admin/users/${id}`),
  updateUser: (id, data) => http.put(`/admin/users/${id}`, data),

  notices: () => http.get('/admin/notices'),
  addNotice: (data) => http.post('/admin/notices', data),
  updateNotice: (id, data) => http.put(`/admin/notices/${id}`, data),
  deleteNotice: (id) => http.delete(`/admin/notices/${id}`),

  reviews: (params) => http.get('/admin/reviews', { params }),
  deleteReview: (id) => http.delete(`/admin/reviews/${id}`),
}
