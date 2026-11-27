<template>
  <section class="stats panel" aria-labelledby="stats-heading">
    <header><p class="kicker">PLAYER / STATS</p><h2 id="stats-heading">我的球场数据</h2></header>
    <p v-if="busy" class="state" role="status">正在读取打球记录…</p>
    <p v-else-if="error" class="state" role="alert">{{ error }} <el-button @click="load">重新加载数据</el-button></p>
    <template v-else-if="stats">
      <p v-if="!stats.totalBookings" class="empty">还没有预约记录。<router-link to="/courts" class="text-leather">去找场地 →</router-link></p>
      <dl class="figures">
        <div v-for="item in figures" :key="item.label"><dt>{{ item.label }}</dt><dd class="num">{{ item.value }}<small>{{ item.unit }}</small></dd></div>
      </dl>
      <div class="ledger-line"><span>待上场 <b>{{ stats.upcoming }}</b> 场</span><span>爽约 <b>{{ stats.noShow }}</b> 场</span><span>未取消订单金额 <b>¥{{ money(stats.spent) }}</b></span></div>
      <h3>近六个月打球时长</h3>
      <div v-if="maxHours" class="chart" aria-label="每月打球时长（小时）">
        <div v-for="(month, i) in stats.months" :key="month" class="month"><b class="num">{{ stats.monthHours[i] }} h</b><div class="bar"><i :style="{height: `${stats.monthHours[i] / maxHours * 100}%`} "/></div><small>{{ month }}</small></div>
      </div>
      <p v-else class="muted">这段时间还没有上场记录。</p>
      <h3>常去场地</h3>
      <ol v-if="stats.favoriteCourts.length"><li v-for="(court, i) in stats.favoriteCourts" :key="i"><i :style="{background: court.color}"/>{{ court.name }}<b>{{ court.hours }} 小时</b></li></ol>
      <p v-else class="muted">打过一场后，就能看到你的常去场地。</p>
      <p v-if="stats.favoriteHour != null" class="preference">最常打球的时段：<b>{{ rangeLabel(stats.favoriteHour, stats.favoriteHour + 1) }}</b></p>
    </template>
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { bookingApi } from '@/api'
import { money, rangeLabel } from '@/utils/format'
const stats = ref(null), busy = ref(true), error = ref('')
const maxHours = computed(() => Math.max(0, ...stats.value.monthHours))
const figures = computed(() => {
  const s = stats.value
  const attended = s.played + s.noShow > 0
  return [
    { label: '全部预约', value: s.totalBookings, unit: '场' }, { label: '已上场', value: s.played, unit: '场' },
    { label: '累计时长', value: s.hours, unit: '小时' }, { label: '到场率', value: attended ? s.attendanceRate : '—', unit: attended ? '%' : '' }
  ]
})
async function load() {
  busy.value = true; error.value = ''
  try { stats.value = await bookingApi.myStats() }
  catch (e) { error.value = e.message || '打球记录未能加载。' }
  finally { busy.value = false }
}
onMounted(load)
</script>

<style scoped>
.stats { padding: clamp(16px,2.5vw,28px); min-width: 0; }.kicker { color: var(--leather-hi); font: 700 13px var(--font-num); letter-spacing: .16em; margin-bottom: 5px; }.stats h2 { font-size: 24px; }.stats h3 { font-size: 16px; margin: 22px 0 9px; }.state,.empty,.preference { color: var(--chalk-300); font-size: 14px; margin-top: 16px; }.figures { display: grid; grid-template-columns: repeat(4,minmax(0,1fr)); gap: 10px; margin: 20px 0 12px; }.figures dt, .chart small, .stats .muted, .ledger-line { color: var(--chalk-300); font-size: 13px; }.figures dd { margin: 0; font-size: clamp(25px,3vw,38px); font-weight: 750; line-height: 1.3; }.figures dd small { margin-left: 3px; font: 12px var(--font-body); }.ledger-line { display: flex; flex-wrap: wrap; gap: 4px 16px; padding: 10px 0; border-block: var(--line); }.ledger-line b, .preference b { color: var(--chalk-100); }.chart { display: grid; grid-template-columns: repeat(6,1fr); gap: 8px; }.month { display: grid; justify-items: center; }.bar { width: min(100%,30px); height: 70px; display: flex; align-items: end; background: var(--wood-700); border-radius: 4px 4px 0 0; overflow: hidden; }.bar i { width: 100%; background: var(--leather); }.chart b { color: var(--amber); font-size: 15px; }.stats ol { list-style: none; padding: 0; margin: 0; }.stats li { display: flex; align-items: baseline; gap: 8px; padding: 5px 0; font-size: 14px; overflow-wrap: anywhere; }.stats li i { height: 8px; width: 8px; border-radius: 2px; flex-shrink: 0; }.stats li b { margin-left: auto; white-space: nowrap; }
@media(max-width:390px) { .figures { grid-template-columns: repeat(2,1fr); } }
</style>
