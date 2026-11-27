<template>
  <div class="bench">
    <header class="bench-head">
      <div>
        <p class="eyebrow">HOOPS &nbsp;/&nbsp; BENCH REPORT</p>
        <h2 class="headline">场边运营台</h2>
      </div>
      <RouterLink class="button board-link" :to="{ name: 'screen', query: { days } }" target="_blank" rel="noopener">
        <Monitor />打开场馆大屏<TopRight />
      </RouterLink>
    </header>

    <div class="toolbar">
      <div class="periods" role="group" aria-label="统计周期">
        <button v-for="n in PERIODS" :key="n" type="button" :aria-pressed="days === n" @click="setPeriod(n)">近 {{ n }} 天</button>
      </div>
      <span v-if="data?.updated" class="stamp">数据更新于 {{ data.updated }}</span>
      <button type="button" class="button" :disabled="loading" @click="refresh"><Refresh />{{ loading ? '读取中' : '刷新' }}</button>
    </div>

    <div v-if="error" class="notice warn" role="alert">
      <div><strong>{{ data ? '刷新失败，保留上次统计' : '暂时无法读取运营数据' }}</strong><p>{{ error }}</p></div>
      <button type="button" class="button" :disabled="loading" @click="refresh">重试</button>
    </div>
    <div v-if="!data && !error" class="notice" role="status"><i class="lamp" />正在读取近 {{ days }} 天的运营统计…</div>

    <template v-if="data">
      <dl class="scoreboard" aria-label="运营指标">
        <div class="score lead" :style="{ '--digits': money(data.kpi.revenue).length + 1 }"><dt>周期总营收</dt><dd class="num"><small>¥</small>{{ money(data.kpi.revenue) }}</dd><dd class="score-info">含取消扣费</dd></div>
        <div class="score"><dt>有效订单</dt><dd class="num">{{ count(data.kpi.orders) }}<small>单</small></dd><dd class="score-info">今日有效订单 {{ count(data.kpi.todayOrders) }} 单</dd></div>
        <div class="score"><dt>场地利用率</dt><dd class="num">{{ percent(data.kpi.utilization) }}</dd><dd class="score-info">预约小时 / 可用场地小时</dd></div>
        <div class="score"><dt>未来 7 天待到场</dt><dd class="num">{{ count(data.kpi.upcoming) }}<small>单</small></dd><dd class="score-info"><RouterLink :to="{ name: 'admin-schedule' }">查看排期 →</RouterLink></dd></div>
      </dl>

      <div class="analysis-grid">
        <section class="card">
          <ArenaHeatView :snapshot="data" :days="days" height="230px" />
        </section>
        <section class="card demand">
          <header class="card-head"><div><p class="eyebrow">02 &nbsp;/&nbsp; PEAK HOURS</p><h3>时段与场地偏好</h3></div></header>
          <template v-if="data.heat.busiest.length">
            <div class="peak-readout"><span>最忙一小时</span><strong class="num" :title="data.heat.busiest.join('、')">{{ data.heat.busiest[0] }}</strong></div>
            <p class="peak-note">该时段累计 {{ count(data.heat.peakHours) }} 场地小时<span v-if="data.heat.busiest.length > 1"> · {{ data.heat.busiest.length }} 个时段并列</span></p>
          </template>
          <p v-else class="peak-note">暂无可比较的高峰时段</p>
          <div v-for="mix in data.mixes" :key="mix.label" class="mix">
            <div class="mix-label"><span>{{ mix.first }} <b>{{ count(mix.left) }} 小时</b></span><span>{{ mix.second }} <b>{{ count(mix.right) }} 小时</b></span></div>
            <div class="meter split" :class="{ blank: !mix.total }" aria-hidden="true"><i :style="{ width: barWidth(mix.share ?? 0) }" /></div>
          </div>
          <p class="caption">高峰价：工作日 18:00 起及周末全天</p>
        </section>

        <section class="card">
          <header class="card-head"><div><p class="eyebrow">03 &nbsp;/&nbsp; BOX SCORE</p><h3>营收与订单走势</h3></div><span class="tag">近 {{ days }} 天</span></header>
          <template v-if="data.hasTrend">
            <div class="legend"><span><i class="line-key" />左轴：预约营收（元）</span><span><i class="bar-key" />右轴：有效订单（单）</span></div>
            <EChart :option="revenueChart" height="206px" role="img" :aria-label="`近 ${days} 天逐日预约营收与有效订单走势`" />
            <p class="caption">按预约使用日期统计，不含取消费用。</p>
          </template>
          <p v-else class="empty">本周期没有有效订单，暂无营收趋势。</p>
        </section>
        <section class="card">
          <header class="card-head"><div><p class="eyebrow">04 &nbsp;/&nbsp; COURT RANK</p><h3>场地经营排行</h3></div>
            <select v-model="rankBy" aria-label="场地排序依据"><option value="utilization">按利用率</option><option value="revenue">按营收</option><option value="hours">按预约小时</option></select>
          </header>
          <ol v-if="courts.length" class="ranks">
            <li v-for="(c, i) in courts" :key="c.name + i"><span class="place num">{{ String(i + 1).padStart(2, '0') }}</span>
              <div class="rank-detail"><div class="rank-title"><strong>{{ c.name }}</strong><span>{{ percent(c.utilization) }}</span></div>
                <div class="meter" aria-hidden="true"><i :style="{ width: barWidth(c.utilization) }" /></div>
                <div class="rank-note"><span>预约 {{ count(c.hours) }} 小时</span><span>营收 ¥{{ money(c.revenue) }}</span></div>
              </div>
            </li>
          </ol>
          <p v-else class="empty">暂无场地可供比较。</p>
        </section>
      </div>

      <section class="card activity">
        <header class="card-head"><div><p class="eyebrow">BOOKING DESK</p><h3>最近预约动态</h3></div><RouterLink class="more" :to="{ name: 'admin-bookings' }">全部订单 →</RouterLink></header>
        <p class="feed-caption">按下单时间排列，不受统计周期筛选</p>
        <ul v-if="data.latest.length" class="feed"><li v-for="(b, i) in data.latest.slice(0, 6)" :key="i">
          <div><strong>{{ b.court }}</strong><span>{{ b.nickname }} · {{ dayjs(b.date).format('MM-DD') }} {{ rangeLabel(b.start, b.end) }}</span></div>
          <div><strong class="num">¥{{ money(b.amount) }}</strong><span>{{ statusLabel(b.status) }}</span></div>
        </li></ul>
        <p v-else class="empty">暂无预约动态。</p>
        <div class="desk-foot"><span>周期爽约率 <b>{{ percent(data.kpi.noShowRate) }}</b></span>
          <span v-for="s in data.statuses" :key="s.key">{{ statusLabel(s.key) }} <b>{{ count(s.value) }}</b></span>
        </div>
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { Monitor, Refresh, TopRight } from '@element-plus/icons-vue'
import EChart from '@/components/EChart.vue'
import ArenaHeatView from './ArenaHeatView.vue'
import { dayjs, money, rangeLabel, statusLabel } from '@/utils/format'
import { PERIODS, barWidth, count, percent, rankCourts, trendOption, useArenaDashboard } from './arenaAnalytics'

const { days, setPeriod, snapshot: data, loading, error, refresh } = useArenaDashboard()
const rankBy = ref('utilization')
const courts = computed(() => data.value ? rankCourts(data.value.courts, rankBy.value) : [])
const revenueChart = computed(() => data.value && trendOption(data.value.trend))
</script>

<style scoped>
.bench { max-width: 1520px; margin: 0 auto; min-width: 0; container: bench / inline-size; }
.bench-head, .toolbar, .card-head, .caption, .rank-title, .rank-note, .mix-label, .peak-readout, .desk-foot, .feed li, .notice { display: flex; align-items: center; justify-content: space-between; gap: 8px 16px; flex-wrap: wrap; }
.bench-head { padding: 4px 0 19px; border-bottom: var(--line-strong); }
.eyebrow { font: 700 13px/1.2 var(--font-num); color: var(--leather-hi); letter-spacing: .14em; }
.headline { margin-top: 6px; font-size: clamp(28px, 3vw, 44px); }
.button, .periods button, select { min-height: 36px; border: var(--line-strong); border-radius: var(--r-sm); background: var(--wood-800); color: var(--chalk-100); font: 500 14px var(--font-body); cursor: pointer; }
.button { display: inline-flex; align-items: center; justify-content: center; gap: 7px; padding: 6px 12px; }
.button svg { width: 16px; height: 16px; }
.button:disabled { opacity: .65; cursor: wait; }
.button:hover:not(:disabled), select:hover { border-color: var(--amber); }
.board-link { background: var(--amber); border-color: var(--amber); color: var(--wood-900); font-weight: 700; }
.board-link:hover { background: var(--chalk-50); }
.board-link svg:last-child { width: 12px; }
.toolbar { justify-content: flex-start; padding: 14px 0; }
.periods { display: inline-flex; gap: 2px; border: var(--line); border-radius: var(--r-sm); padding: 2px; background: var(--wood-900); }
.periods button { min-height: 32px; border: 0; padding: 4px 12px; background: transparent; color: var(--chalk-300); }
.periods button:hover, .periods button[aria-pressed='true'] { background: var(--wood-600); color: var(--chalk-50); }
.stamp { margin-left: auto; color: var(--chalk-300); font-size: 13px; font-variant-numeric: tabular-nums; }
.notice, .empty { padding: 22px; color: var(--chalk-300); border: var(--line); border-radius: var(--r-sm); }
.notice { justify-content: flex-start; margin-bottom: 14px; }
.notice strong { color: var(--chalk-50); }
.notice p { font-size: 13px; }
.warn { border-color: var(--amber); }
.lamp { width: 8px; height: 8px; border-radius: 50%; background: var(--amber); }
.scoreboard { display: grid; grid-template-columns: 1.25fr repeat(3, minmax(0, 1fr)); margin: 0 0 17px; border: var(--line-strong); border-top: 3px solid var(--leather); border-radius: var(--r-md); background: var(--wood-900); }
.score { container-type: inline-size; min-width: 0; padding: clamp(13px, 1.5vw, 23px); }
.score + .score { border-left: var(--line); }
.score dt { font-size: 14px; color: var(--chalk-100); }
.score dd.num { margin: 8px 0; font-size: clamp(30px, 3.1vw, 49px); font-weight: 700; line-height: 1; color: var(--chalk-50); overflow-wrap: anywhere; }
.score small { font: 500 .42em var(--font-body); margin-inline: 2px; }
.score.lead .num { font-size: clamp(16px, calc(192cqi / var(--digits)), clamp(30px, 3.1vw, 49px)); }
.score.lead .num, .peak-readout strong { color: var(--amber); }
.score .score-info, .score a, .caption, .feed-caption, .rank-note, .desk-foot { font-size: 13px; color: var(--chalk-300); }
.score .score-info { margin: 0; }
.score a, .more { color: var(--leather-hi); }
.score a:hover, .more:hover { text-decoration: underline; }
.analysis-grid { display: grid; grid-template-columns: minmax(0, 1.3fr) minmax(0, 1fr); gap: 16px; }
.card { min-width: 0; padding: clamp(14px, 1.6vw, 24px); border: var(--line); border-radius: var(--r-md); background: var(--wood-800); }
.card-head { margin-bottom: 16px; }
.card-head h3 { margin-top: 5px; font-size: clamp(18px, 1.5vw, 23px); }
.tag { padding: 2px 8px; border: var(--line-strong); border-radius: 4px; color: var(--chalk-300); font-size: 12px; }
.caption { margin-top: 12px; line-height: 1.5; }
.key, .legend span { display: inline-flex; align-items: center; gap: 6px; }
.ramp { width: 52px; height: 7px; background: linear-gradient(90deg, var(--wood-600), var(--leather-lo), var(--leather), var(--amber)); }
.peak-readout { justify-content: flex-start; column-gap: 12px; }
.peak-readout span, .peak-note, .mix-label { color: var(--chalk-300); font-size: 13px; }
.peak-readout strong { font-size: clamp(27px, 2.5vw, 42px); line-height: 1.15; }
.mix { margin: 20px 0 0; }
.mix-label { margin-bottom: 7px; }
.mix-label b { color: var(--chalk-100); font-weight: 600; }
.meter { height: 6px; background: var(--wood-600); border-radius: 3px; overflow: hidden; }
.meter i { display: block; height: 100%; background: var(--leather-hi); }
.split { background: var(--wood-400); }
.split.blank { background: var(--wood-600); }
.split i { background: var(--amber); }
.legend, .desk-foot { display: flex; flex-wrap: wrap; gap: 6px 16px; color: var(--chalk-300); font-size: 13px; }
.line-key { width: 15px; height: 3px; background: var(--leather-hi); }
.bar-key { width: 8px; height: 10px; background: #889eaf; }
select { max-width: 100%; padding: 3px 8px; }
.ranks, .feed { list-style: none; margin: 0; padding: 0; }
.ranks { max-height: 241px; overflow-y: auto; }
.ranks li { display: flex; align-items: flex-start; gap: 12px; padding: 6px 0 10px; }
.place { font-size: 19px; line-height: 1.25; color: var(--chalk-300); }
.ranks li:first-child .place { color: var(--amber); }
.rank-detail { flex: 1; min-width: 0; }
.rank-title { align-items: baseline; margin-bottom: 6px; line-height: 1.35; }
.rank-title strong, .feed strong, .feed span { overflow-wrap: anywhere; }
.rank-title span { color: var(--amber); font-variant-numeric: tabular-nums; }
.rank-note { margin-top: 4px; }
.empty { min-height: 110px; display: grid; place-content: center; text-align: center; border-style: dashed; }
.activity { margin-top: 16px; }
.activity .card-head { margin-bottom: 6px; }
.feed { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); column-gap: 28px; margin-top: 8px; }
.feed li { padding: 9px 0; border-bottom: var(--line); flex-wrap: nowrap; }
.feed li > div { min-width: 0; }
.feed li > div:last-child { text-align: right; }
.feed strong, .feed span { display: block; }
.feed span { font-size: 13px; color: var(--chalk-300); }
.desk-foot { justify-content: flex-start; margin-top: 14px; }
.desk-foot b { color: var(--chalk-100); }
.more { font-size: 14px; }
@container bench (max-width: 760px) {
  .analysis-grid, .feed { grid-template-columns: minmax(0, 1fr); }
  .scoreboard { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .score:nth-child(3) { border-left: 0; }
  .score:nth-child(n+3) { border-top: var(--line); }
}
@container bench (max-width: 440px) {
  .toolbar { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 6px; }
  .stamp { grid-column: 1 / -1; margin: 0; order: 2; }
  .toolbar > .button { grid-area: 1 / 2; }
  .periods button { flex: 1; padding-inline: 3px; }
  .score { padding: 12px; }
  .score .score-info, .score a { font-size: 12px; }
  .rank-title, .rank-note { gap: 4px 8px; }
}
</style>
