<template>
  <HoopsOpsFrame section="排期" title="场地排期" description="按天查看场地占用。选择有预约人的时段，可核对订单、签到与退款记录。">
    <template #actions><router-link class="ops-btn" :to="{ name: 'admin-bookings', query: { date } }"><el-icon><Tickets /></el-icon>查看当日订单</router-link></template>
    <HoopsOpsFeed ref="feed" title="全馆排期" unit="块场地" :load="loadSchedule" :params="params" :rows-of="getRows"
      empty="当天没有可展示的场地" hint="已关闭的场地不在排期中，历史订单仍可在预约订单中查询。">
      <template #filters>
        <div class="ops-toolbar schedule-toolbar">
          <div class="ops-date-nav">
            <button type="button" class="ops-btn" aria-label="前一天" @click="shift(-1)"><el-icon><ArrowLeft /></el-icon></button>
            <label class="ops-field"><span class="sr-only">排期日期</span><input type="date" :value="date" required @change="setDate" /></label>
            <button type="button" class="ops-btn" aria-label="后一天" @click="shift(1)"><el-icon><ArrowRight /></el-icon></button>
            <button type="button" class="ops-btn is-quiet" @click="date = today()">今天</button>
          </div>
          <div class="ops-segments" role="group" aria-label="排期显示方式">
            <button type="button" :aria-pressed="!listView" @click="listView = false">时段图</button>
            <button type="button" :aria-pressed="listView" @click="listView = true">场次列表</button>
          </div>
        </div>
      </template>
      <template #default="{ data }">
        <div class="schedule-caption">
          <strong>{{ dayjs(data.date).format('M月D日 dddd') }}</strong>
          <span>排期内 {{ data.sessions.length }} 场预约 · 空闲 {{ data.freeSlots }} 个小时段</span>
        </div>
        <template v-if="!listView">
          <div class="schedule-grid"><SlotGrid :schedule="data" readonly show-names :link-courts="false" @pick-booking="detailId = $event" /></div>
          <div class="schedule-key"><span><i class="occupied"></i>已预约</span><span><i class="free"></i>空闲</span><span><i class="past"></i>已过</span><span><i class="closed"></i>未开放</span><small>左右滑动查看全部时段</small></div>
        </template>
        <div v-else-if="!data.sessions.length" class="ops-state"><strong>排期内暂无预约</strong><p>切换到时段图可查看空闲与未开放时段。</p></div>
        <ul v-else class="session-list">
          <li v-for="item in data.sessions" :key="item.id">
            <button type="button" @click="detailId = item.id">
              <strong>{{ rangeLabel(item.startHour, item.endHour) }}</strong>
              <span>{{ item.court }} · {{ item.nickname || '预约人未显示' }}</span>
              <BookingStatus :status="item.status" /><span class="session-more">订单详情 ›</span>
            </button>
          </li>
        </ul>
      </template>
    </HoopsOpsFeed>
    <HoopsOpsBookingSheet v-model="detailId" @changed="feed?.reload()" />
  </HoopsOpsFrame>
</template>

<script setup>
import { computed, ref } from 'vue'
import { adminApi } from '@/api'
import SlotGrid from '@/components/SlotGrid.vue'
import BookingStatus from '@/components/BookingStatus.vue'
import { dayjs, rangeLabel } from '@/utils/format'
import HoopsOpsFrame from './HoopsOpsFrame.vue'
import HoopsOpsFeed from './HoopsOpsFeed.vue'
import HoopsOpsBookingSheet from './HoopsOpsBookingSheet.vue'

const today = () => dayjs().format('YYYY-MM-DD')
const date = ref(today())
const params = computed(() => ({ date: date.value }))
const feed = ref(null)
const detailId = ref(null)
const listView = ref(false)
const getRows = data => data?.rows
function shift(days) { date.value = dayjs(date.value).add(days, 'day').format('YYYY-MM-DD') }
function setDate(event) {
  if (event.target.value && event.target.validity.valid) date.value = event.target.value
  else event.target.value = date.value
}
async function loadSchedule({ date }) {
  const data = await adminApi.schedule(date)
  const byId = new Map()
  for (const row of data.rows) {
    for (const cell of row.cells) {
      if (cell.bookingId == null || byId.has(cell.bookingId)) continue
      byId.set(cell.bookingId, { id: cell.bookingId, court: row.court.name, startHour: cell.startHour,
        endHour: cell.endHour, nickname: cell.nickname, status: cell.bookingStatus })
    }
  }
  const sessions = [...byId.values()].sort((a, b) => a.startHour - b.startHour || a.id - b.id)
  return { ...data, sessions }
}
</script>

<style scoped>
.schedule-toolbar { justify-content: space-between; }
.ops-date-nav, .schedule-key, .schedule-caption { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.schedule-caption { padding: 18px 20px 10px; justify-content: space-between; }
.schedule-caption span, .schedule-key { color: var(--chalk-300); font-size: 13px; }
.schedule-grid { min-width: 0; padding: 0 16px; }
.schedule-key { padding: 14px 20px 18px; gap: 13px; }
.schedule-key span { display: inline-flex; align-items: center; gap: 5px; }
.schedule-key i { width: 13px; height: 13px; border-radius: 3px; border: var(--line-strong); }
.occupied { background: #885b38; } .free { background: var(--wood-800); } .past { background: var(--wood-900); }
.closed { background: linear-gradient(transparent 45%, var(--wood-500) 46% 55%, transparent 56%); }
.schedule-key small { margin-left: auto; }
.session-list { margin: 0; padding: 0 20px 14px; list-style: none; }
.session-list li + li { border-top: var(--line); }
.session-list button { display: grid; grid-template-columns: 135px 1fr auto auto; gap: 14px; align-items: center; width: 100%; padding: 14px 4px; text-align: left; font: inherit; color: var(--chalk-100); background: transparent; border: 0; cursor: pointer; }
.session-more { color: var(--leather-hi); font-size: 13px; }
@media (max-width: 650px) { .ops-date-nav { width: 100%; } .ops-date-nav .ops-field { width: auto; flex: 1; } .session-list button { grid-template-columns: 1fr auto; } .session-list button > :nth-child(2) { grid-row: 2; grid-column: 1; } .schedule-grid :deep(.grid) { grid-template-columns: 112px repeat(var(--cols), minmax(46px, 1fr)); } }
</style>
