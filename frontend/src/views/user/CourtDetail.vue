<template>
  <section class="container court-page">
    <nav class="crumb" aria-label="当前位置"><router-link :to="{ name: 'courts' }">← 全部场地</router-link><span v-if="court"> / {{ court.name }}</span></nav>
    <p v-if="loading" class="state panel" role="status">正在读取场地…</p>
    <div v-else-if="error" class="state panel" role="alert"><h1>{{ notFound ? '找不到这块场地' : '场地详情未能加载' }}</h1><p>{{ error }}</p><el-button v-if="!notFound" @click="loadCourt">重新加载</el-button></div>
    <template v-else-if="court">
      <header class="hero">
        <div class="visual panel" :aria-label="`${court.name} 场地预览`">
          <Court3D :key="court.id" :variant="court.courtType === 'OUTDOOR' ? 'outdoor' : 'indoor'" :color="court.themeColor || undefined" :intro="false" />
          <span class="visual-label">场地示意</span>
        </div>
        <div class="identity">
          <div class="overline"><span class="kicker">COURT / {{ String(court.id).padStart(2, '0') }}</span><span class="status" :class="{ open: isOpen }"><i class="dot"/>{{ COURT_STATUS[court.status]?.label || '未开放' }}</span></div>
          <h1>{{ court.name }}</h1>
          <p v-if="court.description" class="description">{{ court.description }}</p>
          <dl class="facts">
            <div><dt>场地</dt><dd>{{ [COURT_TYPE[court.courtType], court.floorType].filter(Boolean).join(' · ') }}</dd></div>
            <div v-if="court.location"><dt>位置</dt><dd>{{ court.location }}</dd></div>
            <div><dt>开放时间</dt><dd>{{ hourLabel(court.openHour) }} – {{ hourLabel(court.closeHour) }}</dd></div>
            <div v-if="court.capacity != null"><dt>容纳人数</dt><dd>{{ court.capacity }} 人</dd></div>
          </dl>
          <div v-if="amenities.length" class="amenities"><span v-for="item in amenities" :key="item">{{ item }}</span></div>
          <p class="rates">平时 <b class="num">¥{{ money(court.price) }}</b> / 小时 <span>高峰 ¥{{ money(court.peakPrice) }} / 小时</span></p>
          <a v-if="isOpen" class="primary-link" href="#availability">查看可约时段 ↓</a>
          <p v-else class="maintenance">{{ court.status === 'MAINTAIN' ? '场地维护中，暂不接受预约。' : '这块场地暂不接受预约。' }}</p>
        </div>
      </header>

      <section id="availability" class="block">
        <header class="section-head"><div><h2>场地排期</h2><p class="muted">每格一小时。点可约的时段，就能带着选择去预约。</p></div><el-button :loading="slotsLoading" @click="loadAvailability">刷新排期</el-button></header>
        <p v-if="slotsLoading" class="state panel" role="status">正在读取空闲时段…</p>
        <div v-else-if="slotsError" class="state panel" role="alert">{{ slotsError }} <el-button text @click="loadAvailability">重新加载排期</el-button></div>
        <p v-else-if="!days.length" class="state panel">暂时没有可查看的排期。</p>
        <template v-else>
          <div class="days" role="group" aria-label="选择预约日期">
            <button v-for="day in days" :key="day.date" type="button" :aria-pressed="day.date === selectedDay.date" :aria-label="day.date" @click="chooseDate(day.date)">
              <span>{{ dayjs(day.date).isSame(dayjs(), 'day') ? '今天' : weekLabel(day.date) }}</span><b class="num">{{ dayjs(day.date).format('MM/DD') }}</b>
            </button>
          </div>
          <div class="slot-panel panel">
            <div class="section-head"><p><b>{{ dateLabel(selectedDay.date) }}</b><span class="muted"> · {{ !isOpen ? '暂停预约' : selectedDay.freeSlots ? `${selectedDay.freeSlots} 个时段可约` : '暂无可约时段' }}</span></p>
              <router-link v-if="isOpen && selectedDay.freeSlots > 0" :to="bookLink()" class="text-leather">选连续时段 →</router-link></div>
            <p v-if="!selectedDay.cells.length" class="muted">当天还没有排出时段。</p>
            <div v-else class="slot-grid">
              <template v-for="cell in selectedDay.cells" :key="cell.hour">
                <router-link v-if="isOpen && cell.state === 'FREE'" class="slot free" :to="bookLink(cell.hour)" :aria-label="`预约 ${rangeLabel(cell.hour, cell.hour + 1)}，${money(cell.price)} 元`">
                  <b class="num">{{ hourLabel(cell.hour) }}</b><small>可约 · ¥{{ money(cell.price) }}</small><span v-if="cell.peak" class="peak">高峰</span>
                </router-link>
                <router-link v-else-if="cell.state === 'MINE' && cell.bookingId" class="slot mine" :to="{ name: 'booking', params: { id: cell.bookingId } }"><b class="num">{{ hourLabel(cell.hour) }}</b><small>我的预约 ↗</small></router-link>
                <div v-else class="slot" :class="{ booked: cell.state === 'BOOKED' }"><b class="num">{{ hourLabel(cell.hour) }}</b><small>{{ cellLabels[cell.state] || '未开放' }}</small></div>
              </template>
            </div>
          </div>
        </template>
      </section>

      <section class="block" aria-labelledby="reviews-title">
        <header class="section-head"><div><h2 id="reviews-title">球友评价</h2><p class="muted">{{ detail.reviewCount }} 条评价</p></div></header>
        <div class="reviews-layout">
          <aside class="ratings panel"><p class="muted">场地评分</p><p v-if="detail.rating != null" class="score num">{{ Number(detail.rating).toFixed(1) }}<small> / 5</small></p><p v-else>暂无评分</p>
            <div v-for="(count, index) in detail.ratingDist" :key="index" class="rating-line"><span>{{ 5 - index }} 星</span><div class="track"><i :style="{ width: `${detail.reviewCount ? count / detail.reviewCount * 100 : 0}%` }" /></div><span>{{ count }}</span></div>
          </aside>
          <div class="reviews panel" :aria-busy="reviewsLoading">
            <p v-if="reviewsLoading" role="status">正在读取评价…</p>
            <div v-else-if="reviewsError" role="alert">{{ reviewsError }} <el-button text @click="loadReviews(reviewPage)">重新加载评价</el-button></div>
            <p v-else-if="!reviews.length" class="muted">还没有球友留下评价。</p>
            <template v-else><article v-for="review in reviews" :key="review.id" class="review">
              <UserAvatar :name="review.nickname" :color="review.avatarColor" :size="36" />
              <div><div class="byline"><b>{{ review.nickname || '球友' }}</b><span class="stars" :aria-label="`${review.rating} 星`">{{ '★'.repeat(review.rating) }}<span>{{ '☆'.repeat(5 - review.rating) }}</span></span></div>
                <p>{{ review.content || '只打了分，没有写文字。' }}</p><time :datetime="review.createdAt">{{ dayjs(review.createdAt).format('YYYY.MM.DD') }}</time></div>
            </article></template>
            <nav v-if="reviewTotal > pageSize" class="pager" aria-label="评价分页">
              <el-button :disabled="reviewsLoading || reviewPage <= 1" @click="loadReviews(reviewPage - 1)">上一页</el-button><span>{{ reviewPage }} / {{ Math.ceil(reviewTotal / pageSize) }}</span><el-button :disabled="reviewsLoading || reviewPage * pageSize >= reviewTotal" @click="loadReviews(reviewPage + 1)">下一页</el-button>
            </nav>
          </div>
        </div>
      </section>
    </template>
  </section>
</template>

<script setup>
import { computed, defineAsyncComponent, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { publicApi } from '@/api'
import UserAvatar from '@/components/UserAvatar.vue'
import { useRulesStore } from '@/stores/rules'
import { COURT_STATUS, COURT_TYPE, dateLabel, dayjs, features, hourLabel, money, rangeLabel, weekLabel } from '@/utils/format'

const Court3D = defineAsyncComponent(() => import('@/components/Court3D.vue'))
const route = useRoute()
const router = useRouter()
const rules = useRulesStore()
const detail = ref(null)
const court = computed(() => detail.value?.court)
const isOpen = computed(() => court.value?.status === 'OPEN')
const amenities = computed(() => features(court.value?.features))
const loading = ref(true), error = ref(''), notFound = ref(false)
const days = ref([]), slotsLoading = ref(false), slotsError = ref('')
const selectedDay = computed(() => days.value.find(d => d.date === route.query.date) || days.value[0])
const reviews = ref([]), reviewsLoading = ref(false), reviewsError = ref(''), reviewPage = ref(1), reviewTotal = ref(0)
const pageSize = 6
const cellLabels = { BOOKED: '已被预约', PAST: '已过时', CLOSED: '未开放', MINE: '我的预约' }
let generation = 0, slotRequest = 0, reviewRequest = 0

function chooseDate(date) {
  router.replace({ name: 'court', params: { id: court.value.id }, query: { ...route.query, date }, hash: route.hash })
}
function bookLink(hour) {
  const query = { date: selectedDay.value.date, court: court.value.id }
  if (hour != null) Object.assign(query, { start: hour, end: hour + 1 })
  return { name: 'book', query }
}
async function loadCourt() {
  const id = route.params.id
  const current = ++generation
  ++slotRequest; ++reviewRequest
  detail.value = null; days.value = []; reviews.value = []; reviewPage.value = 1; reviewTotal.value = 0
  loading.value = true; error.value = ''; notFound.value = false
  try {
    if (!/^[1-9]\d*$/.test(id)) { notFound.value = true; error.value = '场地编号无效。'; return }
    const result = await publicApi.court(id)
    if (current !== generation) return
    detail.value = result
    loadAvailability()
    loadReviews(1)
  } catch (e) {
    if (current === generation) { notFound.value = e.code === 404; error.value = e.message || '请稍后再试。' }
  } finally {
    if (current === generation) loading.value = false
  }
}
async function loadAvailability() {
  const id = court.value.id, request = ++slotRequest
  slotsLoading.value = true; slotsError.value = ''
  try {
    await rules.load()
    if (request !== slotRequest) return
    const result = await publicApi.courtAvailability(id, rules.maxDaysAhead + 1)
    if (request === slotRequest) days.value = result
  } catch (e) {
    if (request === slotRequest) slotsError.value = e.message || '排期未能加载。'
  } finally {
    if (request === slotRequest) slotsLoading.value = false
  }
}
async function loadReviews(page) {
  const request = ++reviewRequest
  reviewPage.value = page; reviewsLoading.value = true; reviewsError.value = ''
  try {
    const result = await publicApi.courtReviews(court.value.id, page, pageSize)
    if (request === reviewRequest) { reviews.value = result.records; reviewTotal.value = result.total }
  } catch (e) {
    if (request === reviewRequest) reviewsError.value = e.message || '评价未能加载。'
  } finally {
    if (request === reviewRequest) reviewsLoading.value = false
  }
}
watch(() => route.name === 'court' && route.params.id, id => { if (id) loadCourt() }, { immediate: true })
onBeforeUnmount(() => { ++generation; ++slotRequest; ++reviewRequest })
</script>

<style scoped>
.court-page { padding-block: clamp(20px, 3vw, 38px) 72px; }
.crumb, .description, .rates, .hero dt, .rating-line, .review time, .pager { color: var(--chalk-300); }
.crumb { margin-bottom: 18px; font-size: 14px; }.crumb a:hover { color: var(--leather-hi); }
.hero { display: grid; grid-template-columns: minmax(0,1.15fr) minmax(0,1fr); gap: clamp(18px,3.5vw,45px); }
.visual { min-height: 330px; position: relative; overflow: hidden; background: var(--wood-900); }.visual :deep(.court3d) { position: absolute; inset: 0; min-height: 0; }
.visual-label { position: absolute; top: 14px; left: 16px; padding: 2px 9px; background: var(--wood-850); border: var(--line); border-radius: var(--r-sm); font-size: 12px; pointer-events: none; }
.identity { padding: 8px 0; min-width: 0; overflow-wrap: anywhere; }.overline,.section-head,.byline,.pager { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.overline,.section-head { justify-content: space-between; }.kicker { font: 700 15px var(--font-num); letter-spacing: .17em; color: var(--leather-hi); }.status { display: inline-flex; align-items: center; gap: 5px; color: var(--amber); font-size: 13px; }.status.open { color: var(--clock); }.status i { background: currentColor; }
.identity h1 { margin: 12px 0; font-size: clamp(28px,3.8vw,48px); }.description { line-height: 1.8; }
.facts { display: grid; gap: 5px; margin: 18px 0; }.facts div { display: flex; gap: 12px; font-size: 14px; }.facts dt { min-width: 60px; }.facts dd { margin: 0; }
.amenities { display: flex; flex-wrap: wrap; gap: 6px; }.amenities span { border: var(--line-strong); font-size: 12px; border-radius: var(--r-sm); padding: 2px 8px; }
.rates { border-top: var(--line); margin: 18px 0 12px; padding-top: 12px; font-size: 13px; }.rates b { color: var(--amber); font-size: 28px; }.rates span { margin-left: 12px; }.maintenance { color: var(--amber); }
.primary-link { display: inline-block; padding: 9px 16px; border-radius: var(--r-md); background: var(--leather); color: var(--chalk-50); font-weight: 650; }
.block { margin-top: clamp(32px,5vw,62px); scroll-margin-top: calc(var(--header-h) + 14px); }.section-head { margin-bottom: 16px; }.section-head h2 { font-size: 26px; }.section-head p, .slot-panel .text-leather { font-size: 14px; }.section-head .muted { margin-top: 5px; }
.days { display: flex; gap: 7px; overflow-x: auto; padding: 3px 3px 7px; }.days button { flex: 1 0 66px; padding: 8px; display: grid; gap: 3px; border: var(--line); border-radius: var(--r-md); background: var(--wood-800); color: var(--chalk-300); font-size: 12px; cursor: pointer; }.days b { font-size: 21px; }.days button[aria-pressed=true] { background: var(--chalk-50); color: var(--wood-900); }
.slot-panel,.ratings,.reviews { margin-top: 8px; padding: clamp(14px,2vw,24px); min-width: 0; }.slot-grid { display: grid; grid-template-columns: repeat(auto-fit,minmax(100px,1fr)); gap: 7px; }
.slot { position: relative; display: grid; align-content: center; min-height: 64px; padding: 7px 10px; color: var(--chalk-300); background: var(--wood-900); border: var(--line); border-radius: var(--r-sm); }.slot b { font-size: 19px; }.slot small { font-size: 12px; }.slot.free { color: var(--clock); background: color-mix(in srgb,var(--clock) 7%,var(--wood-800)); border-color: color-mix(in srgb,var(--clock) 40%,var(--wood-600)); }.slot.free:hover { border-color: var(--clock); }.slot.mine,.peak { color: var(--amber); }.peak { position: absolute; right: 5px; top: 4px; font-size: 10px; }.slot.booked { background: repeating-linear-gradient(135deg,var(--wood-700) 0 3px,var(--wood-800) 3px 7px); }
.state { padding: 32px 16px; text-align: center; color: var(--chalk-300); }.state h1 { font-size: 24px; }.state p { margin: 8px 0 14px; }
.reviews-layout { display: grid; align-items: start; grid-template-columns: minmax(170px,1fr) minmax(0,3fr); gap: 16px; }.score { font-size: 48px; line-height: 1.2; color: var(--amber); }.score small { font-size: 16px; }.rating-line { display: grid; grid-template-columns: 30px 1fr auto; gap: 8px; align-items: center; margin-top: 5px; font-size: 12px; }.track { height: 5px; border-radius: 9px; overflow: hidden; background: var(--wood-600); }.track i { display: block; height: 100%; background: var(--amber); }
.review { display: flex; gap: 12px; padding: 13px 0; border-bottom: var(--line); }.review:first-child { padding-top: 0; }.review:last-child { border: none; }.review>div { min-width: 0; }.review p { white-space: pre-wrap; overflow-wrap: anywhere; }.review time,.stars { font-size: 12px; }.stars { color: var(--amber); }.stars span { color: var(--chalk-300); }.pager { justify-content: center; margin-top: 16px; font-size: 13px; }
@media(max-width:760px) { .hero,.reviews-layout { grid-template-columns: minmax(0,1fr); }.visual { min-height: 0; height: clamp(265px,65vw,370px); }.slot-grid { grid-template-columns: repeat(auto-fit,minmax(78px,1fr)); } }
</style>
