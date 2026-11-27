<template>
  <section class="container ticket-page">
    <header class="page-head">
      <div>
        <div class="ticket-kicker">PLAYER LOCKER / 01</div>
        <h1 data-art="MY GAME">我的预约</h1>
        <p class="sub">每一场球，从一张入场券开始。</p>
      </div>
      <router-link class="ticket-link" to="/book">去选时段 <span aria-hidden="true">↗</span></router-link>
    </header>
    <div class="season-line" v-if="stats">
      <div>
        <strong>{{ stats.upcoming }}</strong
        ><span>待上场</span>
      </div>
      <div>
        <strong>{{ stats.played }}</strong
        ><span>已到场</span>
      </div>
      <div>
        <strong>{{ stats.hours }}<small> h</small></strong
        ><span>累计打球</span>
      </div>
    </div>
    <nav class="ticket-filters" aria-label="按预约状态筛选">
      <button
        v-for="tab in tabs"
        :key="tab.value"
        type="button"
        :aria-pressed="filter === tab.value"
        @click="choose(tab.value)"
      >
        {{ tab.label }}
      </button>
    </nav>
    <p v-if="error" class="ticket-message" role="alert">
      {{ error }} <el-button text @click="load">重新加载</el-button>
    </p>
    <div v-else v-loading="loading" class="tickets" :aria-busy="loading">
      <router-link
        v-for="b in list"
        :key="b.id"
        :to="'/my/bookings/' + b.id"
        class="ticket-row"
        :style="{ '--accent': b.courtColor }"
      >
        <span class="stub-date"
          ><small>{{ dayjs(b.bookDate).format('YYYY / MM') }}</small
          ><b>{{ dayjs(b.bookDate).format('DD') }}</b
          ><small>{{ weekLabel(b.bookDate) }}</small></span
        >
        <div class="match">
          <BookingStatus :status="b.status" />
          <h2>{{ b.courtName }}</h2>
          <span>{{ rangeLabel(b.startHour, b.endHour) }} · {{ b.courtLocation }}</span>
        </div>
        <span class="ticket-end"
          ><b>¥{{ money(b.amount) }}</b
          ><small>{{ b.status === 'BOOKED' ? '查看入场券' : '查看详情' }} →</small></span
        >
      </router-link>
      <div v-if="!loading && !list.length" class="ticket-empty">
        <h2>这里还没有场次</h2>
        <p>换个状态看看，或者去约下一场。</p>
        <router-link class="ticket-link" to="/book">打开预约日历 →</router-link>
      </div>
    </div>
    <el-pagination
      v-if="total > size"
      v-model:current-page="page"
      :page-size="size"
      :total="total"
      layout="prev, pager, next"
      @current-change="load"
    />
  </section>
</template>
<script setup>
import { onMounted, ref } from 'vue'
import { bookingApi } from '@/api'
import BookingStatus from '@/components/BookingStatus.vue'
import { dayjs, money, rangeLabel, weekLabel } from '@/utils/format'
const tabs = [
  { label: '全部', value: '' },
  { label: '待使用', value: 'BOOKED' },
  { label: '进行中', value: 'CHECKED_IN' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '已取消', value: 'CANCELLED' },
  { label: '爽约', value: 'NO_SHOW' },
]
const list = ref([]),
  total = ref(0),
  stats = ref(null),
  filter = ref(''),
  page = ref(1),
  loading = ref(false),
  error = ref('')
const size = 8
let seq = 0
function choose(value) {
  if (value === filter.value) return
  filter.value = value
  page.value = 1
  load()
}
async function load() {
  const id = ++seq
  loading.value = true
  error.value = ''
  try {
    const result = await bookingApi.mine({ page: page.value, size, status: filter.value || undefined })
    if (id === seq) {
      list.value = result.records
      total.value = result.total
    }
  } catch (e) {
    if (id === seq) error.value = e.message
  } finally {
    if (id === seq) loading.value = false
  }
}
onMounted(() => {
  load()
  bookingApi
    .myStats()
    .then((v) => (stats.value = v))
    .catch(() => {})
})
</script>
<style scoped>
.ticket-page {
  padding-block: clamp(24px, 5vw, 62px) 72px;
}
.ticket-kicker {
  font: 700 14px var(--font-num);
  letter-spacing: 0.17em;
  color: var(--leather-hi);
  margin-bottom: 8px;
}
.ticket-link {
  font-weight: 650;
  color: var(--leather-hi);
}
.ticket-filters {
  display: flex;
  gap: 7px;
  margin: 28px 0 18px;
  overflow-x: auto;
  padding: 3px;
}
.ticket-filters button {
  white-space: nowrap;
  border: var(--line);
  border-radius: 20px;
  background: transparent;
  padding: 7px 16px;
  color: var(--chalk-300);
  cursor: pointer;
}
.ticket-filters button[aria-pressed='true'] {
  color: var(--wood-900);
  background: var(--chalk-50);
  border-color: var(--chalk-50);
}
.season-line {
  display: flex;
  gap: clamp(16px, 9vw, 140px);
  border-block: var(--line);
  padding: 17px 0;
}
.season-line div {
  display: grid;
  gap: 2px;
}
.season-line strong,
.stub-date b,
.ticket-end b {
  font: 800 40px/1.1 var(--font-num);
}
.season-line small {
  font-size: 20px;
}
.season-line span,
.match > span:last-child,
.ticket-end small,
.stub-date small {
  color: var(--chalk-300);
  font-size: 13px;
}
.tickets {
  display: grid;
  gap: 12px;
  min-height: 110px;
}
.ticket-row {
  border: var(--line);
  border-radius: 12px;
  display: grid;
  grid-template-columns: minmax(84px, 116px) 1fr auto;
  align-items: center;
  background: var(--wood-800);
  overflow: hidden;
  transition: border-color 0.15s;
}
.ticket-row:hover {
  border-color: var(--accent, var(--leather));
}
.stub-date {
  border-right: 1px dashed var(--wood-500);
  border-left: 4px solid var(--accent, var(--leather));
  display: grid;
  justify-items: center;
  align-content: center;
  align-self: stretch;
  gap: 1px;
  background: var(--wood-700);
}
.stub-date b {
  font-size: 44px;
}
.match {
  padding: 19px 24px;
}
.match h2 {
  font-size: clamp(16px, 2.1vw, 23px);
  margin: 5px 0;
}
.ticket-end {
  display: grid;
  justify-items: end;
  gap: 7px;
  padding-right: 24px;
}
.ticket-end b {
  font-size: 27px;
}
.ticket-empty,
.ticket-message {
  padding: 35px 18px;
  text-align: center;
}
.ticket-empty p {
  margin: 8px 0 20px;
  color: var(--chalk-300);
}
.el-pagination {
  margin-top: 22px;
}
@media (max-width: 580px) {
  .ticket-row {
    grid-template-columns: 64px 1fr auto;
  }
  .stub-date small {
    font-size: 10px;
  }
  .match {
    padding: 14px 10px;
  }
  .match > span:last-child {
    font-size: 11px;
  }
  .ticket-end {
    padding-right: 9px;
  }
  .ticket-end small {
    font-size: 11px;
  }
  .ticket-end b {
    font-size: 21px;
  }
  .season-line {
    justify-content: space-around;
  }
}
</style>
