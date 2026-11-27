import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import relativeTime from 'dayjs/plugin/relativeTime'
import isoWeek from 'dayjs/plugin/isoWeek'

dayjs.locale('zh-cn')
dayjs.extend(relativeTime)
dayjs.extend(isoWeek)

export { dayjs }

/** 预约状态：文案、颜色、Element Plus tag 类型 */
export const BOOKING_STATUS = {
  BOOKED: { label: '待使用', color: 'var(--amber)', tag: 'warning' },
  CHECKED_IN: { label: '进行中', color: 'var(--clock)', tag: 'success' },
  COMPLETED: { label: '已完成', color: 'var(--chalk-300)', tag: 'info' },
  CANCELLED: { label: '已取消', color: 'var(--wood-400)', tag: 'info' },
  NO_SHOW: { label: '爽约', color: 'var(--foul)', tag: 'danger' }
}

export const COURT_STATUS = {
  OPEN: { label: '开放中', tag: 'success' },
  MAINTAIN: { label: '维护中', tag: 'warning' },
  CLOSED: { label: '已关闭', tag: 'info' }
}

export const COURT_TYPE = {
  INDOOR: '室内',
  OUTDOOR: '室外'
}

export const WALLET_TYPE = {
  RECHARGE: { label: '充值', color: 'var(--clock)' },
  PAY: { label: '支付', color: 'var(--chalk-100)' },
  REFUND: { label: '退款', color: 'var(--sky)' }
}

export const statusLabel = (s) => BOOKING_STATUS[s]?.label || s

/** 金额：整数不带小数，非整数保留两位 */
export function money(v) {
  const n = Number(v || 0)
  return Number.isInteger(n) ? String(n) : n.toFixed(2)
}

export function hourLabel(h) {
  return `${String(h).padStart(2, '0')}:00`
}

export function rangeLabel(start, end) {
  return `${hourLabel(start)} - ${hourLabel(end)}`
}

/** 2026-11-28 → 11月28日 周六；今天/明天/后天用口语 */
export function dateLabel(d, withWeek = true) {
  const day = dayjs(d)
  const diff = day.startOf('day').diff(dayjs().startOf('day'), 'day')
  const names = { 0: '今天', 1: '明天', 2: '后天', '-1': '昨天' }
  const base = day.format('M月D日')
  const week = '周' + '日一二三四五六'[day.day()]
  if (names[diff] !== undefined) return withWeek ? `${base} ${names[diff]}` : names[diff]
  return withWeek ? `${base} ${week}` : base
}

export function weekLabel(d) {
  return '周' + '日一二三四五六'[dayjs(d).day()]
}

export function timeAgo(t) {
  return t ? dayjs(t).fromNow() : ''
}

export function creditColor(score) {
  if (score >= 95) return 'var(--clock)'
  if (score >= 80) return 'var(--sky)'
  if (score >= 60) return 'var(--amber)'
  return 'var(--foul)'
}

export function creditLevel(score) {
  if (score >= 95) return '信用极好'
  if (score >= 80) return '信用良好'
  if (score >= 60) return '信用一般'
  return '限制预约'
}

/** 设施标签 */
export function features(str) {
  return (str || '').split(',').map((s) => s.trim()).filter(Boolean)
}

/** 头像取昵称首字 */
export function initial(name) {
  return (name || '?').trim().slice(0, 1).toUpperCase()
}
