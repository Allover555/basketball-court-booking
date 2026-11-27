import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { adminApi } from '@/api'
import { dayjs, hourLabel, money } from '@/utils/format'

export const PERIODS = [7, 30, 90]
export const LIVE_INTERVAL = 60_000
export const count = (value) => value.toLocaleString('zh-CN')
export const percent = (value) => `${value.toFixed(1)}%`
export const barWidth = (value) => `${Math.min(100, Math.max(0, value))}%`

function check(condition) {
  if (!condition) throw new Error('统计数据不完整，请重新读取。')
}

function number(value) {
  check((typeof value === 'number' || (typeof value === 'string' && value.trim())) && Number.isFinite(Number(value)))
  return Number(value)
}

function hourRange(label) {
  const hour = parseInt(label, 10)
  return `${hourLabel(hour)}–${hourLabel(hour + 1)}`
}

function demandMix(label, dist, first, second) {
  // Grouped maps omit categories without bookings; an absent map is not a count of zero.
  check(dist && typeof dist === 'object' && !Array.isArray(dist))
  const left = number(dist[first] ?? 0)
  const right = number(dist[second] ?? 0)
  return { label, first, second, left, right, total: left + right, share: left + right ? 100 * left / (left + right) : null }
}

export function readSnapshot(raw) {
  check(raw?.kpi && raw.trend && raw.heatmap && Array.isArray(raw.courtRank) && Array.isArray(raw.latest))
  const kpi = Object.fromEntries(['orders', 'revenue', 'utilization', 'noShowRate', 'todayOrders', 'todayRevenue', 'upcoming']
    .map((key) => [key, number(raw.kpi[key])]))
  const { dates, orders, revenue } = raw.trend
  check([dates, orders, revenue].every(Array.isArray) && dates.length === orders.length && dates.length === revenue.length)
  const trend = { dates, orders: orders.map(number), revenue: revenue.map(number) }
  const { hours, days, data } = raw.heatmap
  check([hours, days, data].every(Array.isArray))
  const totals = hours.map(() => 0)
  let max = 0
  // Each cell is [opening-hour offset, Monday-based weekday index, booked court-hours].
  const cells = data.map(([x, y, value]) => {
    check(Number.isInteger(x) && x >= 0 && x < hours.length && Number.isInteger(y) && y >= 0 && y < days.length)
    const booked = number(value)
    totals[x] += booked
    max = Math.max(max, booked)
    return [x, y, booked]
  })
  const peakHours = Math.max(0, ...totals)
  const busiest = hours.filter((_, index) => peakHours > 0 && totals[index] === peakHours).map(hourRange)
  const courts = raw.courtRank.map((c) => ({
    name: c.name || '未命名场地', revenue: number(c.revenue), hours: number(c.hours), utilization: number(c.utilization)
  }))
  const distribution = raw.statusDist
  check(distribution && typeof distribution === 'object' && !Array.isArray(distribution))
  return {
    kpi, trend, courts, latest: raw.latest, occupancy:raw.courtHeatmap,
    hasTrend: trend.orders.some((v) => v > 0) || trend.revenue.some((v) => v > 0),
    heat: { hours, days, cells, max, peakHours, busiest },
    mixes: [demandMix('计价时段', raw.peakDist, '高峰时段', '平峰时段'), demandMix('场地类型', raw.typeDist, '室内', '室外')],
    statuses: Object.entries(distribution).map(([key, value]) => ({ key, value: number(value) })),
    updated: raw.generatedAt && dayjs(raw.generatedAt).isValid() ? dayjs(raw.generatedAt).format('MM-DD HH:mm:ss') : ''
  }
}

export function rankCourts(courts, by = 'utilization') {
  return [...courts].sort((a, b) => b[by] - a[by] || b.hours - a.hours)
}

export function useArenaDashboard({ live = false } = {}) {
  const route = useRoute()
  const router = useRouter()
  const pageName = route.name
  const days = computed(() => PERIODS.includes(Number(route.query.days)) ? Number(route.query.days) : 30)
  const snapshot = shallowRef(null)
  const loading = ref(false)
  const error = ref('')
  let revision = 0
  let pendingDays = null
  let timer
  let mounted = false

  function setPeriod(value) {
    if (value !== days.value && PERIODS.includes(value)) {
      return router.replace({ path: route.path, query: { ...route.query, days: String(value) }, hash: route.hash })
    }
  }

  async function refresh() {
    if (!mounted || route.name !== pageName || pendingDays === days.value) return
    clearTimeout(timer)
    const id = ++revision
    pendingDays = days.value
    loading.value = true
    try {
      const result = await adminApi.dashboard(pendingDays)
      if (id !== revision) return
      snapshot.value = readSnapshot(result)
      error.value = ''
    } catch (err) {
      if (id === revision) error.value = err?.message || '未能获取统计，请稍后重试。'
    } finally {
      if (id === revision) {
        loading.value = false
        pendingDays = null
        if (live && !document.hidden) timer = setTimeout(refresh, LIVE_INTERVAL)
      }
    }
  }

  function visibilityChanged() {
    if (document.hidden) clearTimeout(timer)
    else refresh()
  }

  watch(days, () => {
    if (route.name !== pageName) return
    ++revision
    pendingDays = null
    snapshot.value = null // Never attach a new period label to the previous period's data.
    error.value = ''
    refresh()
  }, { flush: 'sync' })

  onMounted(() => {
    mounted = true
    if (live) document.addEventListener('visibilitychange', visibilityChanged)
    refresh()
  })
  onBeforeUnmount(() => {
    mounted = false
    ++revision
    clearTimeout(timer)
    if (live) document.removeEventListener('visibilitychange', visibilityChanged)
  })
  return { days, setPeriod, snapshot, loading, error, refresh }
}

// Canvas paints use concrete HOOPS token values; the EChart wrapper supplies the shared theme.
const chalk = '#a89a88'
const amber = '#ffb020'
const orange = '#ff7a2e'
const axisLabel = { color: chalk, fontSize: 12, hideOverlap: true }
const common = { animation: false, tooltip: { confine: true, renderMode: 'richText' } }
const axisNumber = (v) => Math.abs(v) >= 1e8 ? `${+(v / 1e8).toFixed(1)}亿` : Math.abs(v) >= 1e4 ? `${+(v / 1e4).toFixed(1)}万` : String(v)

export function trendOption(trend) {
  return {
    ...common,
    grid: { left: 4, right: 6, top: 12, bottom: 4, containLabel: true },
    tooltip: {
      ...common.tooltip, trigger: 'axis', axisPointer: { type: 'shadow' },
      formatter: (items) => {
        const i = items[0].dataIndex
        return `${trend.dates[i]}\n预约营收：¥${money(trend.revenue[i])}\n有效订单：${count(trend.orders[i])} 单`
      }
    },
    xAxis: { type: 'category', data: trend.dates, axisLabel: { ...axisLabel, interval: 'auto', margin: 10 } },
    yAxis: [
      { type: 'value', min: 0, splitNumber: 3, axisLabel: { ...axisLabel, formatter: axisNumber } },
      { type: 'value', min: 0, minInterval: 1, splitNumber: 3, axisLabel: { ...axisLabel, formatter: axisNumber }, splitLine: { show: false } }
    ],
    series: [
      { name: '预约营收', type: 'line', data: trend.revenue, showSymbol: trend.dates.length <= 7, symbolSize: 5,
        lineStyle: { color: orange, width: 3 }, itemStyle: { color: orange }, areaStyle: { color: 'rgba(232,89,12,.12)' }, z: 3 },
      { name: '有效订单', type: 'bar', data: trend.orders, yAxisIndex: 1, barMaxWidth: 16, itemStyle: { color: '#889eaf', borderRadius: [2, 2, 0, 0] } }
    ]
  }
}

export function heatOption(heat) {
  return {
    ...common,
    grid: { left: 3, right: 9, top: 4, bottom: 4, containLabel: true },
    tooltip: {
      ...common.tooltip,
      formatter: ({ value: [x, y, v] }) => `${heat.days[y]} ${hourRange(heat.hours[x])}\n累计预约：${count(v)} 场地小时`
    },
    xAxis: { type: 'category', data: heat.hours, axisLabel: { ...axisLabel, interval: 'auto', margin: 10 } },
    yAxis: { type: 'category', data: heat.days, inverse: true, axisLabel: { ...axisLabel, interval: 0, margin: 8 } },
    visualMap: { show: false, dimension: 2, min: 0, max: Math.max(1, heat.max), inRange: { color: ['#30271e', '#9c3a06', '#e8590c', amber] } },
    series: [{ name: '预约小时', type: 'heatmap', data: heat.cells, itemStyle: { borderColor: '#1b1611', borderWidth: 1 },
      emphasis: { itemStyle: { borderColor: '#f7f3ec', borderWidth: 2 } } }]
  }
}
