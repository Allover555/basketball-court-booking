<template>
  <section class="container directory">
    <header class="page-head">
      <div><p class="kicker">HOOPS / COURT INDEX</p><h1 data-art="COURTS">找场地</h1><p class="sub">看看地板、设施和价格，挑个合适的地方开打。</p></div>
      <router-link :to="{ name: 'book' }" class="action">按日期找空场 →</router-link>
    </header>

    <div class="filters panel" role="search" aria-label="筛选场地">
      <el-input v-model="search" clearable aria-label="搜索场地、位置或设施" placeholder="搜索场地、位置或设施" :prefix-icon="Search" size="large" />
      <div class="choices" aria-label="场地类型">
        <button v-for="option in types" :key="option.value" type="button" :aria-pressed="type === option.value" @click="setQuery({ type: option.value || undefined })">{{ option.label }}</button>
      </div>
      <label class="open-only"><input type="checkbox" :checked="onlyOpen" @change="setQuery({ open: $event.target.checked ? '1' : undefined })" /> 只看开放中</label>
    </div>

    <p v-if="loading" class="feedback panel" role="status">正在找场地…</p>
    <div v-else-if="error" class="feedback panel" role="alert"><h2>场地列表未能加载</h2><p>{{ error }}</p><el-button @click="loadCourts">重新加载</el-button></div>
    <template v-else>
      <p class="result muted" role="status">共找到 <b class="num">{{ results.length }}</b> 块场地</p>
      <div v-if="!results.length" class="feedback panel">
        <h2>{{ hasFilters ? '没有找到匹配的场地' : '暂无场地' }}</h2>
        <p>{{ hasFilters ? '试试更短的关键词，或清除筛选再看看。' : '球馆公布场地后会在这里展示。' }}</p>
        <el-button v-if="hasFilters" @click="setQuery({ q: undefined, type: undefined, open: undefined })">清除筛选</el-button>
      </div>
      <div v-else class="cards">
        <article v-for="{ court, rating, reviewCount } in results" :key="court.id" class="court-card panel" :style="{ '--accent': court.themeColor || 'var(--leather)' }">
          <router-link class="main-link" :to="detailLink(court.id)" :aria-label="`查看${court.name}详情`">
            <div class="map"><CourtMini :color="court.themeColor || undefined" :outdoor="court.courtType === 'OUTDOOR'" />
              <span class="badge" :class="{ maintenance: court.status !== 'OPEN' }"><i class="dot" />{{ COURT_STATUS[court.status]?.label || '未开放' }}</span>
            </div>
            <div class="info">
              <div class="meta"><span>{{ COURT_TYPE[court.courtType] }}<template v-if="court.floorType"> · {{ court.floorType }}</template></span><span :class="{ rating: rating != null }">{{ rating == null ? '暂无评分' : `★ ${rating}（${reviewCount}）` }}</span></div>
              <h2>{{ court.name }}</h2>
              <p v-if="court.location" class="location"><el-icon><Location /></el-icon>{{ court.location }}</p>
              <p class="facilities">{{ features(court.features).join(' · ') }}</p>
            </div>
          </router-link>
          <footer>
            <div><p><b class="num">¥{{ money(court.price) }}</b><small> / 小时</small></p><small>高峰 ¥{{ money(court.peakPrice) }} / 小时</small></div>
            <router-link v-if="court.status === 'OPEN'" class="action" :to="{ name: 'book', query: { court: court.id, date: bookingDate } }">查看排期 →</router-link>
            <router-link v-else class="action" :to="detailLink(court.id)">场地详情 →</router-link>
          </footer>
        </article>
      </div>
    </template>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Location, Search } from '@element-plus/icons-vue'
import { publicApi } from '@/api'
import { useRulesStore } from '@/stores/rules'
import CourtMini from '@/components/CourtMini.vue'
import { COURT_STATUS, COURT_TYPE, dayjs, features, money } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const rules = useRulesStore()
const types = [{ label: '全部', value: '' }, ...Object.entries(COURT_TYPE).map(([value, label]) => ({ value, label }))]
const type = computed(() => types.some(t => t.value === route.query.type) ? route.query.type : '')
const onlyOpen = computed(() => route.query.open === '1')
const search = computed({
  get: () => typeof route.query.q === 'string' ? route.query.q : '',
  set: q => setQuery({ q: q || undefined })
})
const hasFilters = computed(() => Boolean(type.value || search.value.trim() || onlyOpen.value))
const bookingDate = computed(() => {
  const raw = route.query.date, today = dayjs().startOf('day')
  if (typeof raw === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(raw)) {
    const candidate = dayjs(raw), ahead = candidate.diff(today, 'day')
    if (candidate.format('YYYY-MM-DD') === raw && ahead >= 0 && ahead <= rules.maxDaysAhead) return raw
  }
  return today.format('YYYY-MM-DD')
})
const courts = ref([])
const loading = ref(true)
const error = ref('')
let sequence = 0

const results = computed(() => {
  const words = search.value.trim().toLowerCase().split(/\s+/).filter(Boolean)
  return courts.value.filter(({ court }) => {
    if (onlyOpen.value && court.status !== 'OPEN') return false
    const text = [court.name, court.location, court.floorType, court.features, court.description, COURT_TYPE[court.courtType]].filter(Boolean).join(' ').toLowerCase()
    return words.every(word => text.includes(word))
  })
})

function setQuery(patch) {
  router.replace({ name: 'courts', query: { ...route.query, ...patch } })
}
function detailLink(id) {
  return { name: 'court', params: { id }, query: route.query.date ? { date: bookingDate.value } : {} }
}
async function loadCourts() {
  const request = ++sequence
  loading.value = true
  error.value = ''
  try {
    const list = await publicApi.courts(type.value || undefined)
    if (request === sequence) courts.value = list
  } catch (e) {
    if (request === sequence) error.value = e.message || '请稍后重试。'
  } finally {
    if (request === sequence) loading.value = false
  }
}
watch(type, () => { if (route.name === 'courts') loadCourts() }, { immediate: true })
onBeforeUnmount(() => { ++sequence })
</script>

<style scoped>
.directory { padding-block: clamp(26px, 5vw, 62px) 72px; }
.kicker { font: 700 13px var(--font-num); letter-spacing: .18em; color: var(--leather-hi); margin-bottom: 8px; }
.action { color: var(--leather-hi); font-weight: 650; font-size: 14px; }
.action:hover { color: var(--chalk-50); }
.filters { display: flex; align-items: center; gap: 18px; padding: 14px 18px; }
.filters .el-input { flex: 1; min-width: 140px; }
.choices { display: inline-flex; gap: 3px; padding: 3px; background: var(--wood-900); border-radius: var(--r-md); }
.choices button { border: 0; border-radius: var(--r-sm); background: none; color: var(--chalk-300); font-size: 14px; padding: 8px 14px; cursor: pointer; }
.choices button[aria-pressed=true] { color: var(--wood-900); background: var(--chalk-50); }
.open-only { display: flex; align-items: center; gap: 5px; color: var(--chalk-100); white-space: nowrap; font-size: 13px; cursor: pointer; }
.open-only input { accent-color: var(--leather); }
.result { margin: 18px 0 12px; font-size: 13px; }.result b { color: var(--chalk-50); font-size: 21px; }
.feedback { text-align: center; padding: 44px 16px; margin-top: 16px; color: var(--chalk-300); }.feedback h2 { font-size: 21px; }.feedback p { margin: 8px 0 16px; }
.cards { display: grid; grid-template-columns: repeat(3,minmax(0,1fr)); gap: 16px; }
.court-card { display: flex; flex-direction: column; overflow: hidden; min-width: 0; }
.court-card:hover, .court-card:focus-within { border-color: var(--accent); }
.main-link { flex: 1; }.main-link:focus-visible { outline-offset: -3px; }
.map { aspect-ratio: 2 / 1; position: relative; border-bottom: var(--line); }
.badge { position: absolute; right: 12px; top: 12px; display: inline-flex; align-items: center; gap: 5px; padding: 3px 9px; border-radius: var(--r-pill); background: var(--wood-900); color: var(--chalk-50); font-size: 12px; }
.badge .dot { background: var(--clock); }.badge.maintenance .dot { background: var(--amber); }
.info { padding: 15px 17px; overflow-wrap: anywhere; }.meta, footer { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.meta, .location, .facilities, footer small { color: var(--chalk-300); font-size: 13px; }.rating { color: var(--amber); }
.info h2 { margin: 7px 0; font-size: 22px; }.location { display: flex; align-items: center; gap: 4px; }.facilities { margin-top: 8px; }
.court-card footer { padding: 12px 17px; border-top: 1px dashed var(--wood-500); }.court-card footer b { font-size: 26px; line-height: 1; }
@media(max-width:920px) { .cards { grid-template-columns: repeat(2,minmax(0,1fr)); } }
@media(max-width:620px) { .cards { grid-template-columns: minmax(0,1fr); }.filters { flex-wrap: wrap; padding: 10px; gap: 9px; }.filters .el-input { flex: 1 0 100%; }.choices button { padding-inline: 10px; }.open-only { margin-left: auto; } }
</style>
