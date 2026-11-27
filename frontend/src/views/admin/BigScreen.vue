<template>
  <main ref="screen" class="arena" :class="{ expanded: isFullscreen }">
    <div class="frame">
      <header class="mast">
        <div class="identity">
          <svg class="court-mark" viewBox="0 0 80 54" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
            <rect x="2" y="2" width="76" height="50" rx="2" /><path d="M40 2v50M2 18h14v18H2m76-18H64v18h14M2 8a20 20 0 0 1 0 38m76-38a20 20 0 0 0 0 38" /><circle cx="40" cy="27" r="7" />
          </svg>
          <div><p class="overline">HOOPS &nbsp;/&nbsp; ARENA LIVE</p><h1>球馆数据大屏</h1></div>
        </div>
        <div class="arena-time"><span>{{ now.format('YYYY.MM.DD') }} · 本地时间</span><time class="num">{{ now.format('HH:mm:ss') }}</time></div>
      </header>

      <div class="rail">
        <div class="periods" role="group" aria-label="统计周期"><button v-for="n in PERIODS" :key="n" type="button" :aria-pressed="days === n" @click="setPeriod(n)">近 {{ n }} 天</button></div>
        <span class="sync" :class="{ stale: error || loading || !data }"><i />{{ loading ? '正在同步' : error ? '同步失败' : '自动刷新' }}<span v-if="data?.updated"> · {{ data.updated }}</span></span>
        <nav aria-label="大屏控制">
          <button type="button" :disabled="loading" @click="refresh"><Refresh />刷新</button>
          <button type="button" :disabled="!isSupported" :aria-pressed="isFullscreen" :title="isSupported ? '切换全屏显示' : '此浏览器不支持全屏'" @click="switchFullscreen"><FullScreen />{{ isFullscreen ? '退出全屏' : '全屏' }}</button>
          <RouterLink :to="{ name: 'admin-dashboard', query: { days } }"><Back />运营后台</RouterLink>
        </nav>
      </div>
      <p v-if="fullscreenError" class="warning" role="status">{{ fullscreenError }}</p>
      <div v-if="error" class="warning" role="alert"><strong>{{ data ? '同步中断，保留上次数据。' : '暂时无法连接运营统计。' }}</strong>{{ error }} <button type="button" :disabled="loading" @click="refresh">重试</button></div>
      <p v-if="!data && !error" class="waiting" role="status">正在接入近 {{ days }} 天的球馆统计…</p>

      <template v-if="data">
        <dl class="digits" aria-label="场边记分牌">
          <div class="receipt" :style="{ '--digits': money(data.kpi.revenue).length + 1 }"><dt>周期总营收 <span>REVENUE</span></dt><dd class="num"><small>¥</small>{{ money(data.kpi.revenue) }}</dd><dd class="score-info">含取消扣费 · 今日预约营收 ¥{{ money(data.kpi.todayRevenue) }}</dd></div>
          <div><dt>有效订单 <span>BOOKINGS</span></dt><dd class="num">{{ count(data.kpi.orders) }}<small>单</small></dd><dd class="score-info">今日 {{ count(data.kpi.todayOrders) }} 单</dd></div>
          <div><dt>场地利用率 <span>UTILIZATION</span></dt><dd class="num">{{ percent(data.kpi.utilization) }}</dd><dd class="score-info">预约小时 / 可用场地小时</dd></div>
          <div><dt>未来待到场 <span>UP NEXT</span></dt><dd class="num">{{ count(data.kpi.upcoming) }}<small>单</small></dd><dd class="score-info">明日起 7 天内已确认预约</dd></div>
        </dl>

        <div class="plots">
          <section class="module">
            <ArenaHeatView :snapshot="data" :days="days" height="var(--plot-h)" />
        </section>
          <section class="module">
            <header class="module-head"><div><p class="overline">DAILY BOX SCORE</p><h2>营收与订单走势</h2></div><span class="period-note">近 {{ days }} 天</span></header>
            <template v-if="data.hasTrend">
              <EChart :option="revenueChart" height="var(--plot-h)" role="img" :aria-label="`近 ${days} 天逐日预约营收与订单，不含取消费用`" />
              <div class="footnote legend"><span><i class="line-key" />左轴：预约营收（元，不含取消费）</span><span><i class="bar-key" />右轴：订单（单）</span></div>
            </template>
            <p v-else class="empty plot-empty">本周期没有有效订单，暂无营收趋势。</p>
          </section>
        </div>

        <div class="lower">
          <section class="module">
            <header class="module-head"><div><p class="overline">COURT LEADERS</p><h2>场地利用率榜</h2></div><span v-if="leaders.length" class="period-note">前 {{ leaders.length }} 场</span></header>
            <ol v-if="leaders.length" class="leaders"><li v-for="(c, i) in leaders" :key="c.name + i">
              <span class="rank-num num">{{ String(i + 1).padStart(2, '0') }}</span>
              <div class="court-name"><strong :title="c.name">{{ c.name }}</strong><span>预约 {{ count(c.hours) }} 小时</span></div>
              <div class="court-meter" aria-hidden="true"><i :style="{ width: barWidth(c.utilization) }" /></div><b class="pct num">{{ percent(c.utilization) }}</b>
            </li></ol><p v-else class="empty">暂无场地。</p>
          </section>
          <section class="module">
            <header class="module-head"><div><p class="overline">HOUR SPLITS</p><h2>时段与场型占比</h2></div><span class="period-note">预约小时</span></header>
            <div v-for="mix in data.mixes" :key="mix.label" class="split">
              <div class="split-title"><strong>{{ mix.first }}</strong><b v-if="mix.total" class="num">{{ percent(mix.share) }}</b><span v-else>暂无预约</span></div>
              <div class="split-track" :class="{ blank: !mix.total }" aria-hidden="true"><i :style="{ width: barWidth(mix.share ?? 0) }" /></div>
              <div class="split-detail"><span>{{ mix.first }} {{ count(mix.left) }} 小时</span><span>{{ mix.second }} {{ count(mix.right) }} 小时</span></div>
            </div>
          </section>
          <section class="module">
            <header class="module-head"><div><p class="overline">SIDELINE WIRE</p><h2>最新预约</h2></div><span class="period-note">不限周期</span></header>
            <ul v-if="data.latest.length" class="wire"><li v-for="(b, i) in data.latest.slice(0, 3)" :key="i">
              <div><strong :title="b.court">{{ b.court }}</strong><span>{{ dayjs(b.date).format('MM-DD') }} · {{ rangeLabel(b.start, b.end) }}</span></div>
              <b>{{ statusLabel(b.status) }}</b>
            </li></ul><p v-else class="empty">暂无预约动态。</p>
          </section>
        </div>
      </template>
      <footer><span>HOOPS &nbsp;/&nbsp; COURTSIDE</span><span>数据每 {{ LIVE_INTERVAL / 1000 }} 秒刷新</span></footer>
    </div>
  </main>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { Back, FullScreen, Refresh } from '@element-plus/icons-vue'
import { useFullscreen } from '@vueuse/core'
import EChart from '@/components/EChart.vue'
import ArenaHeatView from './ArenaHeatView.vue'
import { dayjs, money, rangeLabel, statusLabel } from '@/utils/format'
import { LIVE_INTERVAL, PERIODS, barWidth, count, percent, rankCourts, trendOption, useArenaDashboard } from './arenaAnalytics'

const { days, setPeriod, snapshot: data, loading, error, refresh } = useArenaDashboard({ live: true })
const leaders = computed(() => data.value ? rankCourts(data.value.courts).slice(0, 4) : [])
const revenueChart = computed(() => data.value && trendOption(data.value.trend))
const screen = ref(null)
const { isFullscreen, isSupported, toggle } = useFullscreen(screen, { autoExit: true })
const fullscreenError = ref('')
async function switchFullscreen() {
  fullscreenError.value = ''
  try { await toggle() } catch { fullscreenError.value = '浏览器未允许切换全屏，可继续使用窗口模式。' }
}
const now = ref(dayjs())
let clockTimer
onMounted(() => { clockTimer = setInterval(() => { now.value = dayjs() }, 1000) })
onBeforeUnmount(() => clearInterval(clockTimer))
</script>

<style scoped>
.arena { --plot-h: clamp(160px, 21vh, 290px); --pad: clamp(14px, 1.05vw, 20px); line-height: 1.42; min-height: 100vh; background: var(--wood-900); color: var(--chalk-100); }
.arena:fullscreen, .arena.expanded { height: 100%; width: 100%; overflow: auto; }
.frame { max-width: 2000px; margin: 0 auto; padding: 16px clamp(14px, 2.4vw, 52px) 8px; }
.mast, .identity, .rail, nav, .module-head, .split-title, .split-detail, footer { display: flex; align-items: center; justify-content: space-between; gap: 8px 16px; }
.mast { border-bottom: 2px solid var(--leather); padding-bottom: 12px; flex-wrap: wrap; }
.identity { justify-content: flex-start; }
.court-mark { width: clamp(44px, 5vw, 80px); color: var(--leather-hi); flex: none; }
.overline, footer > :first-child { font: 700 clamp(12px, .9vw, 16px)/1.15 var(--font-num); letter-spacing: .14em; color: var(--leather-hi); }
h1 { margin-top: 4px; font-size: clamp(26px, 2.8vw, 47px); }
.arena-time { display: grid; text-align: right; }
.arena-time span, .period-note, .heat-key, .footnote, .sync, .split-detail, .split-title span, footer { color: var(--chalk-300); font-size: clamp(12px, .95vw, 16px); }
.arena-time time { color: var(--amber); font-size: clamp(32px, 3vw, 52px); font-weight: 700; line-height: 1; }
.rail { padding: 6px 0; flex-wrap: wrap; justify-content: flex-start; }
nav { margin-left: auto; flex-wrap: wrap; gap: 5px; }
.rail button, nav a, .warning button { display: inline-flex; align-items: center; justify-content: center; gap: 5px; min-height: 34px; padding: 3px 9px; background: transparent; color: var(--chalk-100); border: var(--line-strong); border-radius: var(--r-sm); font: 500 13px var(--font-body); cursor: pointer; }
nav svg { width: 15px; height: 15px; }
.rail button:hover:not(:disabled), nav a:hover, .warning button:hover { border-color: var(--amber); color: var(--amber); }
.rail button:disabled, .warning button:disabled { opacity: .55; cursor: default; }
.periods { display: flex; gap: 3px; }
.periods button[aria-pressed='true'] { color: var(--amber); background: var(--wood-700); border-color: var(--amber); }
.sync { display: inline-flex; align-items: center; gap: 5px; flex-wrap: wrap; }
.sync i { width: 7px; height: 7px; border-radius: 50%; background: var(--clock); }
.sync.stale i { background: var(--amber); }
.warning, .waiting { padding: 14px; margin-bottom: 10px; border: 1px solid var(--amber); color: var(--chalk-100); }
.waiting { border: var(--line); min-height: 30vh; display: grid; place-content: center; }
.digits { display: grid; grid-template-columns: 1.3fr repeat(3, minmax(0, 1fr)); margin: 0 0 12px; border: var(--line-strong); background: var(--wood-850); border-radius: var(--r-sm); }
.digits > div { container-type: inline-size; min-width: 0; padding: clamp(10px, 1.15vw, 22px) var(--pad); }
.digits > div + div { border-left: var(--line-strong); }
.digits dt { display: flex; gap: 2px 8px; align-items: baseline; flex-wrap: wrap; color: var(--chalk-50); font-weight: 600; }
.digits dt span { font: 600 12px var(--font-num); color: var(--chalk-300); letter-spacing: .09em; }
.digits dd.num { margin: 5px 0; color: var(--chalk-50); font-size: clamp(34px, 3.5vw, 72px); line-height: 1; font-weight: 750; overflow-wrap: anywhere; }
.digits .receipt { background: radial-gradient(ellipse at 0 0, var(--wood-700), transparent 80%); }
.digits .receipt .num { color: var(--amber); font-size: clamp(16px, calc(192cqi / var(--digits)), clamp(34px, 3.5vw, 72px)); }
.digits small { font: 600 .4em var(--font-body); margin-inline: 3px; }
.digits .score-info { margin: 0; color: var(--chalk-300); font-size: clamp(12px, .93vw, 16px); }
.plots, .lower { display: grid; gap: 12px; }
.plots { grid-template-columns: minmax(0, 1.1fr) minmax(0, 1fr); }
.lower { grid-template-columns: minmax(0, 1.12fr) minmax(0, .9fr) minmax(0, 1fr); margin-top: 12px; }
.module { min-width: 0; padding: var(--pad); border: var(--line); border-radius: var(--r-sm); background: var(--wood-800); }
.module-head { flex-wrap: wrap; margin-bottom: 12px; }
h2 { margin-top: 4px; font-size: clamp(18px, 1.45vw, 28px); }
.heat-key, .legend span { display: inline-flex; align-items: center; gap: 6px; }
.heat-key i { width: 60px; height: 7px; background: linear-gradient(90deg, var(--wood-600), var(--leather-lo), var(--leather), var(--amber)); }
.footnote { padding-top: 8px; line-height: 1.4; }
.footnote b, .pct, .split-title b { color: var(--amber); }
.legend { display: flex; flex-wrap: wrap; gap: 3px 16px; }
.line-key { width: 14px; height: 3px; background: var(--leather-hi); }
.bar-key { width: 8px; height: 10px; background: #889eaf; }
.leaders, .wire { list-style: none; padding: 0; margin: 0; }
.leaders li { display: grid; grid-template-columns: 23px minmax(0, 1.5fr) minmax(25px, .55fr) auto; align-items: center; gap: 8px; }
.leaders li, .wire li { padding: 3px 0; min-height: 32px; border-top: var(--line); }
.rank-num { font-size: 18px; color: var(--chalk-300); }
.court-name, .wire li > div { min-width: 0; }
.court-name strong, .wire strong { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--chalk-50); font-size: clamp(14px, 1.05vw, 20px); }
.court-name span, .wire li span { display: block; color: var(--chalk-300); font-size: clamp(12px, .85vw, 15px); }
.court-meter, .split-track { height: 6px; background: var(--wood-600); }
.court-meter i, .split-track i { display: block; height: 100%; background: var(--leather-hi); }
.pct, .split-title b { font-size: clamp(19px, 1.65vw, 29px); line-height: 1.1; font-weight: 700; }
.split + .split { margin-top: 14px; }
.split-track { margin: 7px 0 4px; background: var(--wood-400); }
.split-track.blank { background: var(--wood-600); }
.split-track i { background: var(--amber); }
.split-detail { flex-wrap: wrap; gap: 0 7px; }
.wire li { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 5px 0; }
.wire li b { flex: none; font-size: 13px; font-weight: 500; color: var(--chalk-300); }
.empty { padding: 18px 10px; color: var(--chalk-300); border: 1px dashed var(--wood-500); text-align: center; }
.plot-empty { min-height: var(--plot-h); display: grid; place-content: center; }
footer { margin-top: 10px; gap: 8px; flex-wrap: wrap; }
@media (min-width: 1050px) {
  .frame { display: flex; flex-direction: column; min-height: 100vh; }
  footer { margin-top: auto; padding-top: 7px; }
  .court-name { display: flex; align-items: baseline; gap: 6px; }
  .court-name span { flex: none; }
}
@media (min-width: 1050px) and (max-height: 820px) {
  .arena { --pad: 12px; --plot-h: clamp(138px, 19vh, 156px); }
  .frame { padding-block: 8px 3px; }
  .mast { padding-bottom: 6px; }
  .digits > div { padding-block: 8px; }
  .module-head { margin-bottom: 6px; }
  .lower .overline { display: none; }
  .digits dd.num { margin-block: 3px; }
}
@media (max-width: 1000px) {
  .lower { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .lower > :last-child { grid-column: 1 / -1; }
  .digits dt span { display: none; }
}
@media (max-width: 700px) {
  .arena { --plot-h: 206px; }
  .frame { padding: 14px; }
  .mast { gap: 10px; }
  .identity { gap: 8px; }
  .court-mark { width: 38px; }
  .arena-time time { font-size: 28px; }
  .rail { gap: 7px; }
  nav { margin-left: 0; }
  .sync { width: 100%; order: 3; }
  .digits { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .digits > div:nth-child(3) { border-left: 0; }
  .digits > div:nth-child(n+3) { border-top: var(--line-strong); }
  .digits dd.num { font-size: 33px; }
  .plots, .lower { grid-template-columns: minmax(0, 1fr); }
  .lower > :last-child { grid-column: auto; }
}
</style>
