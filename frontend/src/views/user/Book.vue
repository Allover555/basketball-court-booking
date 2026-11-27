<template>
  <div class="container page book">
    <div class="page-head">
      <div>
        <h1 data-art="BOOK">预约日历</h1>
        <p class="sub">
          点选或按住拖动，选择同一块场地的连续时段。最多提前 {{ rules.maxDaysAhead }} 天，单次最多
          {{ rules.maxHours }} 小时。
        </p>
      </div>
      <div class="legend" aria-label="图例">
        <span><i class="lg free" />可约</span>
        <span><i class="lg peak" />高峰价</span>
        <span><i class="lg booked" />已被约</span>
        <span><i class="lg mine" />我的</span>
        <span><i class="lg past" />已过 / 未开放</span>
      </div>
    </div>

    <DateStrip v-model="date" :count="rules.maxDaysAhead + 1" />

    <div class="summary">
      <span v-if="schedule" class="muted">
        <span class="num big">{{ filteredSchedule.freeSlots }}</span> 个空闲时段
        <span class="faint">/ 共 {{ filteredSchedule.totalSlots }} 个</span>
      </span>
      <el-segmented v-model="typeFilter" :options="typeOptions" size="default" />
      <el-button :icon="Refresh" circle aria-label="刷新" :loading="loading" @click="load" />
    </div>

    <div v-loading="loading && !schedule" class="grid-panel panel">
      <SlotGrid
        v-if="schedule"
        v-model="selection"
        :schedule="filteredSchedule"
        :max-hours="rules.maxHours"
        :peak-from="rules.peakFrom"
        @limit="onLimit"
        @pick-booking="(id) => router.push(`/my/bookings/${id}`)"
        @blocked="onBlocked"
      />
      <p v-else-if="loadError" role="alert">{{ loadError }} <el-button text @click="load">重试</el-button></p>
      <el-empty v-else-if="!loading" description="暂无可展示的场地" />
    </div>

    <!-- 底部结算条：选中后滑出 -->
    <transition name="dock">
      <div v-if="selection && picked" class="dock" role="region" aria-label="已选时段">
        <div class="container dock-inner">
          <div class="pick">
            <i class="swatch" :style="{ background: picked.court.themeColor }" />
            <div>
              <div class="pick-court">{{ picked.court.name }}</div>
              <div class="pick-time">
                {{ dateLabel(date) }}
                <span class="num">{{ hourLabel(selection.start) }} – {{ hourLabel(selection.end) }}</span>
                <span class="faint">共 {{ selection.end - selection.start }} 小时</span>
              </div>
            </div>
          </div>
          <div class="price-break">
            <span v-for="p in picked.prices" :key="p.hour" class="chip" :class="{ peak: p.peak }">
              {{ p.hour }}点 <span class="num">¥{{ money(p.price) }}</span>
            </span>
          </div>
          <div class="pay">
            <div class="total">
              <span class="faint">合计</span>
              <span class="num amount">¥{{ money(picked.total) }}</span>
            </div>
            <el-button size="large" @click="selection = null">清除</el-button>
            <el-button type="primary" size="large" @click="openConfirm">去确认</el-button>
          </div>
        </div>
      </div>
    </transition>

    <!-- 确认下单 -->
    <el-dialog v-model="confirmOpen" title="确认预约" width="min(460px, 94vw)" align-center append-to-body>
      <div v-if="picked" class="confirm">
        <dl>
          <div>
            <dt>场地</dt>
            <dd>{{ picked.court.name }}</dd>
          </div>
          <div>
            <dt>日期</dt>
            <dd>{{ dateLabel(date) }}</dd>
          </div>
          <div>
            <dt>时段</dt>
            <dd class="num lg">{{ hourLabel(selection.start) }} – {{ hourLabel(selection.end) }}</dd>
          </div>
          <div>
            <dt>应付</dt>
            <dd class="num lg text-amber">¥{{ money(picked.total) }}</dd>
          </div>
          <div v-if="auth.isLogin">
            <dt>余额</dt>
            <dd :class="{ 'text-foul': balanceShort > 0 }">
              ¥{{ money(auth.user?.balance) }}
              <template v-if="balanceShort > 0">，还差 ¥{{ money(balanceShort) }}</template>
            </dd>
          </div>
        </dl>
        <el-input
          v-model="remark"
          type="textarea"
          :rows="2"
          maxlength="200"
          show-word-limit
          placeholder="备注（选填），比如：队内训练 10 人"
        />
        <p class="rule faint">
          开场 {{ rules.freeCancelHours }} 小时前取消全额退款；之后取消退 {{ rules.lateCancelRefundPercent }}%
          并扣 {{ rules.lateCancelPenalty }} 分信用分。 开场
          {{ rules.noshowAfterMinutes }} 分钟后仍未签到记为爽约，扣 {{ rules.noshowPenalty }} 分。
        </p>
      </div>
      <template #footer>
        <el-button @click="confirmOpen = false">再想想</el-button>
        <el-button v-if="balanceShort > 0" type="warning" @click="goRecharge">去充值</el-button>
        <el-button v-else type="primary" :loading="submitting" @click="submit"
          >确认支付 ¥{{ picked ? money(picked.total) : '' }}</el-button
        >
      </template>
    </el-dialog>

    <!-- 预约成功：票根 -->
    <el-dialog
      v-model="successOpen"
      width="min(420px, 94vw)"
      align-center
      append-to-body
      class="success-dialog"
      :show-close="true"
    >
      <div v-if="created" class="success">
        <h2 class="art-grad">约好了</h2>
        <p class="muted">二维码已保存到「我的预约」，到场时出示即可签到。</p>
        <BookingPass :booking="created" />
        <div class="success-actions">
          <el-button @click="successOpen = false">继续约场</el-button>
          <el-button type="primary" @click="router.push(`/my/bookings/${created.id}`)">查看预约</el-button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import confetti from 'canvas-confetti'
import SlotGrid from '@/components/SlotGrid.vue'
import DateStrip from '@/components/DateStrip.vue'
import BookingPass from '@/components/BookingPass.vue'
import { publicApi, bookingApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { useRulesStore } from '@/stores/rules'
import { dayjs, money, hourLabel, dateLabel } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const rules = useRulesStore()

function validDate(d) {
  if (!d || !dayjs(d).isValid()) return null
  const diff = dayjs(d).startOf('day').diff(dayjs().startOf('day'), 'day')
  return diff >= 0 && diff <= rules.maxDaysAhead ? dayjs(d).format('YYYY-MM-DD') : null
}

const date = ref(validDate(route.query.date) || dayjs().format('YYYY-MM-DD'))
const schedule = ref(null)
const loading = ref(false),
  loadError = ref('')
let generation = 0
const selection = ref(null)
const typeFilter = ref('ALL')
const typeOptions = [
  { label: '全部', value: 'ALL' },
  { label: '室内', value: 'INDOOR' },
  { label: '室外', value: 'OUTDOOR' },
]
const confirmOpen = ref(false)
const successOpen = ref(false)
const submitting = ref(false)
const remark = ref('')
const created = ref(null)
const focusCourt = ref(Number(route.query.court) || null)

const filteredSchedule = computed(() => {
  if (!schedule.value) return null
  const rows = schedule.value.rows.filter(
    (r) => typeFilter.value === 'ALL' || r.court.courtType === typeFilter.value,
  )
  const active = rows
    .filter((r) => r.court.status === 'OPEN')
    .flatMap((r) => r.cells.filter((c) => c.hour >= r.court.openHour && c.hour < r.court.closeHour))
  return {
    ...schedule.value,
    rows,
    freeSlots: active.filter((c) => c.state === 'FREE').length,
    totalSlots: active.length,
  }
})

function cents(value) {
  const [whole, fraction = ''] = String(value ?? '0').split('.')
  return Number(whole) * 100 + Number(fraction.padEnd(2, '0').slice(0, 2))
}
function decimal(c) {
  return Math.floor(c / 100) + '.' + String(c % 100).padStart(2, '0')
}
const picked = computed(() => {
  const s = selection.value
  if (!s || schedule.value?.date !== date.value) return null
  const row = schedule.value.rows.find((r) => r.court.id === s.courtId)
  if (!row) return null
  const prices = row.cells.filter((c) => c.hour >= s.start && c.hour < s.end)
  if (prices.length !== s.end - s.start || !prices.every((c) => c.state === 'FREE')) return null
  const totalCents = prices.reduce((n, p) => n + cents(p.price), 0)
  return { court: row.court, prices, total: decimal(totalCents), totalCents }
})
const shortCents = computed(() =>
  picked.value && auth.user ? Math.max(0, picked.value.totalCents - cents(auth.user.balance)) : 0,
)
const balanceShort = computed(() => decimal(shortCents.value))
let refreshTimer
async function load(background = false) {
  const d = date.value,
    token = ++generation
  if (background !== true) loading.value = true
  loadError.value = ''
  try {
    const next = await publicApi.schedule(d)
    if (token !== generation || d !== date.value) return
    schedule.value = next
    if (focusCourt.value) {
      const id = focusCourt.value,
        q = route.query,
        start = Number(q.start),
        end = Number(q.end)
      if (
        typeof q.start === 'string' &&
        typeof q.end === 'string' &&
        Number.isInteger(start) &&
        Number.isInteger(end) &&
        end > start &&
        end - start <= rules.maxHours
      ) {
        selection.value = { courtId: id, start, end }
      }
      highlightCourt(id)
      focusCourt.value = null
    }
    if (selection.value && !picked.value) {
      selection.value = null
      confirmOpen.value = false
      ElMessage.warning('这个时段已不可约，请重新选择')
    }
  } catch (e) {
    if (token === generation) loadError.value = e.message
  } finally {
    if (token === generation) loading.value = false
  }
}
function selectionPath() {
  const s = selection.value
  return s
    ? router.resolve({
        path: '/book',
        query: { date: date.value, court: s.courtId, start: s.start, end: s.end },
      }).fullPath
    : route.fullPath
}

function highlightCourt(id) {
  requestAnimationFrame(() => {
    const el = document.querySelector(`.grid-panel a[href="/courts/${id}"]`)
    el?.scrollIntoView({ behavior: 'smooth', block: 'center' })
  })
}

watch(date, (d) => {
  selection.value = null
  schedule.value = null
  router.replace({ query: { date: d } })
  load()
})

watch(typeFilter, () => {
  if (
    selection.value &&
    picked.value &&
    typeFilter.value !== 'ALL' &&
    picked.value.court.courtType !== typeFilter.value
  ) {
    selection.value = null
  }
})

function onLimit() {
  ElMessage.info(`单次最多预约 ${rules.maxHours} 小时`)
}

function onBlocked(cell) {
  if (cell.state === 'BOOKED') ElMessage.info('这个时段已经有人约了')
}

function openConfirm() {
  if (!auth.isLogin) {
    ElMessageBox.confirm('登录后才能预约，现在去登录吗？你选的时段会保留在当前页面。', '需要登录', {
      confirmButtonText: '去登录',
      cancelButtonText: '取消',
    })
      .then(() => router.push({ name: 'login', query: { redirect: selectionPath() } }))
      .catch(() => {})
    return
  }
  if (auth.user?.creditScore < rules.minCredit) {
    ElMessage.error(`信用分低于 ${rules.minCredit} 分，预约资格已暂停，请联系前台`)
    return
  }
  confirmOpen.value = true
}

function goRecharge() {
  confirmOpen.value = false
  router.push({
    path: '/my',
    query: {
      recharge: Math.min(5000, Math.ceil(shortCents.value / 5000) * 50 || 50),
      returnTo: selectionPath(),
    },
  })
}

async function submit() {
  const s = selection.value
  if (!s || !picked.value || submitting.value) return
  submitting.value = true
  try {
    const b = await bookingApi.create({
      courtId: s.courtId,
      date: date.value,
      startHour: s.start,
      endHour: s.end,
      remark: remark.value || null,
    })
    created.value = b
    confirmOpen.value = false
    successOpen.value = true
    selection.value = null
    remark.value = ''
    if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      confetti({
        particleCount: 90,
        spread: 70,
        origin: { y: 0.65 },
        colors: ['#e8590c', '#ffb020', '#f7f3ec'],
      })
    }
    auth.refresh().catch(() => {})
    load()
  } catch (e) {
    // 冲突：刷新排期
    if (e.code === 409) {
      confirmOpen.value = false
      selection.value = null
      load()
    }
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await rules.load()
  const d = validDate(route.query.date)
  if (d && d !== date.value) date.value = d
  else load()
  // 每 30 秒静默刷新一次，及时反映别人的预约
  refreshTimer = setInterval(() => {
    if (!document.hidden && !loading.value && !confirmOpen.value) load(true)
  }, 30000)
})
onBeforeUnmount(() => {
  ++generation
  clearInterval(refreshTimer)
})
</script>

<style scoped lang="scss">
@use '@/styles/tokens.scss' as *;

.book {
  padding-bottom: 160px;
}

.legend {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  font-size: 13px;
  color: var(--chalk-300);
  span {
    display: inline-flex;
    align-items: center;
    gap: 6px;
  }
  .lg {
    width: 16px;
    height: 16px;
    border-radius: 4px;
    display: inline-block;
    &.free {
      background: var(--wood-800);
      box-shadow: inset 0 0 0 1px var(--wood-600);
    }
    &.peak {
      background: var(--wood-800);
      box-shadow: inset 0 0 0 1px var(--wood-500);
      position: relative;
      &::after {
        content: '';
        position: absolute;
        inset: 5px;
        border-radius: 2px;
        background: var(--chalk-100);
        opacity: 0.6;
      }
    }
    &.booked {
      background: repeating-linear-gradient(135deg, var(--wood-600) 0 3px, var(--wood-800) 3px 6px);
    }
    &.mine {
      background: color-mix(in srgb, var(--leather) 70%, var(--wood-800));
    }
    &.past {
      background: var(--wood-900);
      box-shadow: inset 0 0 0 1px var(--wood-700);
    }
  }
}

.summary {
  display: flex;
  align-items: center;
  gap: 16px;
  margin: 20px 0 12px;
  > span:first-child {
    margin-right: auto;
  }
  .big {
    font-size: 28px;
    font-weight: 800;
    color: var(--clock);
    vertical-align: -2px;
  }
}

.grid-panel {
  padding: 14px 14px 10px;
  min-height: 200px;
}

// ---------------------------------------------------------------- 底部结算条
.dock {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 40;
  background: rgba(15, 12, 9, 0.94);
  backdrop-filter: blur(14px);
  border-top: 2px solid var(--leather);
  box-shadow: 0 -20px 50px rgba(0, 0, 0, 0.5);
  padding: 14px 0 calc(14px + env(safe-area-inset-bottom));
}

.dock-inner {
  display: flex;
  align-items: center;
  gap: 24px;
  @include md {
    flex-wrap: wrap;
    gap: 12px;
  }
}

.pick {
  display: flex;
  align-items: center;
  gap: 12px;
  .swatch {
    width: 5px;
    height: 40px;
    border-radius: 3px;
  }
  .pick-court {
    font-family: var(--font-title);
    font-size: 18px;
    color: var(--chalk-50);
  }
  .pick-time {
    font-size: 14px;
    color: var(--chalk-100);
    display: flex;
    gap: 8px;
    align-items: baseline;
    .num {
      font-size: 18px;
      font-weight: 700;
      color: var(--amber);
    }
  }
}

.price-break {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  @include md {
    display: none;
  }
  .chip {
    font-size: 12px;
    padding: 3px 8px;
    border-radius: 6px;
    border: var(--line);
    color: var(--chalk-300);
    .num {
      color: var(--chalk-100);
      font-size: 14px;
    }
    &.peak {
      border-color: var(--leather-lo);
      .num {
        color: var(--leather-hi);
      }
    }
  }
}

.pay {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 10px;
  @include md {
    width: 100%;
    margin-left: 0;
  }
  .total {
    display: flex;
    flex-direction: column;
    align-items: flex-end;
    margin-right: 8px;
    font-size: 12px;
    @include md {
      margin-right: auto;
      align-items: flex-start;
    }
  }
  .amount {
    font-size: 32px;
    font-weight: 800;
    line-height: 1;
    color: var(--chalk-50);
  }
}

.dock-enter-active,
.dock-leave-active {
  transition:
    transform 0.35s var(--ease-out),
    opacity 0.25s;
}
.dock-enter-from,
.dock-leave-to {
  transform: translateY(100%);
  opacity: 0;
}

// ---------------------------------------------------------------- 确认弹窗
.confirm {
  dl {
    margin: 0 0 16px;
    > div {
      display: flex;
      justify-content: space-between;
      align-items: baseline;
      padding: 10px 0;
      border-bottom: 1px dashed var(--wood-600);
    }
  }
  dt {
    color: var(--chalk-300);
    font-size: 14px;
  }
  dd {
    margin: 0;
    color: var(--chalk-50);
    font-weight: 500;
    &.lg {
      font-size: 22px;
      font-weight: 700;
    }
  }
  .rule {
    margin-top: 12px;
    font-size: 12px;
    line-height: 1.7;
  }
}

.success {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 8px;
  h2 {
    font-size: 30px;
    color: var(--leather-hi);
  }
  > p {
    margin-bottom: 14px;
  }
  .success-actions {
    display: flex;
    gap: 10px;
    margin-top: 18px;
  }
}
</style>
