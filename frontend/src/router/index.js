import { createRouter, createWebHistory } from 'vue-router'
import NProgress from 'nprogress'
import 'nprogress/nprogress.css'
import { useAuthStore } from '@/stores/auth'

NProgress.configure({ showSpinner: false, trickleSpeed: 120 })

/**
 * meta.auth：需要登录
 * meta.admin：需要管理员
 * meta.guest：已登录用户访问时跳走（登录/注册页）
 * meta.bare：不套用户端外壳（全屏页面）
 */
const routes = [
  {
    path: '/',
    component: () => import('@/layouts/UserLayout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('@/views/user/Home.vue'), meta: { title: '首页' } },
      { path: 'book', name: 'book', component: () => import('@/views/user/Book.vue'), meta: { title: '预约日历' } },
      { path: 'courts', name: 'courts', component: () => import('@/views/user/Courts.vue'), meta: { title: '场地' } },
      { path: 'courts/:id', name: 'court', component: () => import('@/views/user/CourtDetail.vue'), meta: { title: '场地详情' } },
      { path: 'notices', name: 'notices', component: () => import('@/views/user/Notices.vue'), meta: { title: '场馆公告' } },
      { path: 'my/bookings', name: 'my-bookings', component: () => import('@/views/user/MyBookings.vue'), meta: { title: '我的预约', auth: true } },
      { path: 'my/bookings/:id', name: 'booking', component: () => import('@/views/user/BookingDetail.vue'), meta: { title: '预约详情', auth: true } },
      { path: 'my/scan', name: 'scan', component: () => import('@/views/user/ScanCheckin.vue'), meta: { title: '扫码签到', auth: true } },
      { path: 'my', name: 'profile', component: () => import('@/views/user/Profile.vue'), meta: { title: '个人中心', auth: true } }
    ]
  },
  { path: '/login', name: 'login', component: () => import('@/views/auth/Login.vue'), meta: { title: '登录', guest: true } },
  { path: '/register', name: 'register', component: () => import('@/views/auth/Register.vue'), meta: { title: '注册', guest: true } },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminLayout.vue'),
    meta: { admin: true },
    children: [
      { path: '', redirect: { name: 'admin-dashboard' } },
      { path: 'dashboard', name: 'admin-dashboard', component: () => import('@/views/admin/Dashboard.vue'), meta: { title: '运营概览', admin: true } },
      { path: 'schedule', name: 'admin-schedule', component: () => import('@/views/admin/Schedule.vue'), meta: { title: '场地排期', admin: true } },
      { path: 'bookings', name: 'admin-bookings', component: () => import('@/views/admin/Bookings.vue'), meta: { title: '预约订单', admin: true } },
      { path: 'checkin', name: 'admin-checkin', component: () => import('@/views/admin/Checkin.vue'), meta: { title: '前台签到', admin: true } },
      { path: 'courts', name: 'admin-courts', component: () => import('@/views/admin/Courts.vue'), meta: { title: '场地管理', admin: true } },
      { path: 'users', name: 'admin-users', component: () => import('@/views/admin/Users.vue'), meta: { title: '用户与信用', admin: true } },
      { path: 'notices', name: 'admin-notices', component: () => import('@/views/admin/Notices.vue'), meta: { title: '公告管理', admin: true } },
      { path: 'reviews', name: 'admin-reviews', component: () => import('@/views/admin/Reviews.vue'), meta: { title: '评价管理', admin: true } }
    ]
  },
  // 数据大屏与场地签到屏：全屏展示，不套外壳
  { path: '/screen', name: 'screen', component: () => import('@/views/admin/BigScreen.vue'), meta: { title: '数据大屏', admin: true, bare: true } },
  { path: '/kiosk/:courtId?', name: 'kiosk', component: () => import('@/views/admin/Kiosk.vue'), meta: { title: '场地签到屏', admin: true, bare: true } },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFound.vue'), meta: { title: '页面不存在' } }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, saved) {
    if (saved) return saved
    if (to.hash) return { el: to.hash, behavior: 'smooth' }
    if (to.path === from.path) return false
    return { top: 0 }
  }
})

router.beforeEach((to) => {
  NProgress.start()
  const auth = useAuthStore()
  const needAdmin = to.matched.some((r) => r.meta.admin)
  const needAuth = needAdmin || to.matched.some((r) => r.meta.auth)
  if (needAuth && !auth.isLogin) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (needAdmin && !auth.isAdmin) {
    return { name: 'home' }
  }
  if (to.meta.guest && auth.isLogin) {
    return auth.isAdmin ? { name: 'admin-dashboard' } : { name: 'home' }
  }
  return true
})

router.afterEach((to) => {
  NProgress.done()
  document.title = to.meta.title ? `${to.meta.title} | HOOPS 篮球场地预约` : 'HOOPS 篮球场地预约'
})

router.onError(() => NProgress.done())

export default router
