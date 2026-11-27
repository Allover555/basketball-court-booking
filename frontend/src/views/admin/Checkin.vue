<template>
  <section class="container page front-desk">
    <header class="page-head">
      <div>
        <p class="eyebrow">FRONT DESK / CHECK-IN</p>
        <h1 data-art="VERIFY">前台签到</h1>
        <p class="sub">扫描球友的预约入场券，或输入 8 位签到码完成核销。</p>
      </div>
      <div class="desk-date num">{{ dayjs().format('MM.DD') }} <span>今日</span></div>
    </header>
    <div class="desk-grid">
      <section class="verify panel">
        <div class="verify-top">
          <div>
            <span class="panel-kicker">VERIFY PASS</span>
            <h2>核销入场券</h2>
          </div>
          <span class="live-dot">LIVE</span>
        </div>
        <GateScanner :disabled="submitting" @decoded="verify" />
        <div class="verify-actions">
          <span class="or">手动输入</span
          ><el-input
            v-model.trim="code"
            class="code-input"
            maxlength="8"
            placeholder="BKAB12CD"
            @keyup.enter="submit"
          /><el-button :loading="submitting" @click="submit">手动核销</el-button>
        </div>
        <p v-if="message" class="verify-message" :class="messageType" role="status">{{ message }}</p>
      </section>
      <aside class="today panel">
        <div class="panel-head">
          <div>
            <span class="panel-kicker">TODAY / {{ todayBookings.length }} BOOKINGS</span>
            <h2>今日场次</h2>
          </div>
          <button class="refresh" type="button" :disabled="loading" @click="load">刷新</button>
        </div>
        <div v-if="loading" class="aside-state">正在读取场次…</div>
        <div v-else-if="!todayBookings.length" class="aside-state">今天还没有可签到的预约</div>
        <div v-else class="booking-list">
          <article
            v-for="b in todayBookings"
            :key="b.id"
            class="booking-line"
            :class="{ open: b.checkinOpen, checked: b.status === 'CHECKED_IN' }"
          >
            <div class="time num">
              {{ String(b.startHour).padStart(2, '0')
              }}<small>—{{ String(b.endHour).padStart(2, '0') }}</small>
            </div>
            <div class="booking-copy">
              <b>{{ b.nickname || '球友' }}</b
              ><span>{{ b.courtName }}</span>
            </div>
            <span class="booking-state">{{
              b.status === 'CHECKED_IN' ? '已签到' : b.checkinOpen ? '可签到' : '未开放'
            }}</span>
          </article>
        </div>
      </aside>
    </div>
    <section v-if="last" class="success-card panel">
      <div class="success-icon">✓</div>
      <div>
        <span class="panel-kicker">CHECK-IN RECORDED</span>
        <h2>{{ last.nickname }} 已签到</h2>
        <p>{{ last.courtName }} · {{ last.bookDate }} · {{ last.startHour }}:00 - {{ last.endHour }}:00</p>
      </div>
      <router-link :to="'/admin/bookings?keyword=' + encodeURIComponent(last.orderNo)" class="desk-link"
        >查看订单 →</router-link
      >
    </section>
  </section>
</template>
<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import GateScanner from '@/components/GateScanner.vue'
import { adminApi } from '@/api'
import { dayjs } from '@/utils/format'
const code = ref(''),
  todayBookings = ref([]),
  loading = ref(false),
  submitting = ref(false),
  message = ref(''),
  messageType = ref(''),
  last = ref(null)
let rosterTimer
async function load() {
  loading.value = true
  try {
    const page = await adminApi.bookings({
      date: dayjs().format('YYYY-MM-DD'),
      status: 'BOOKED,CHECKED_IN',
      size: 100,
    })
    todayBookings.value = page.records
      .slice()
      .sort((a, b) => Number(b.checkinOpen) - Number(a.checkinOpen) || a.startHour - b.startHour)
  } catch (e) {
    message.value = e.message
    messageType.value = 'error'
  } finally {
    loading.value = false
  }
}
async function verify(value) {
  if (submitting.value) return
  value = String(value || '')
    .trim()
    .toUpperCase()
  if (!/^BK[A-Z0-9]{6}$/.test(value)) {
    message.value = '请输入以 BK 开头的 8 位入场码'
    messageType.value = 'error'
    return
  }
  submitting.value = true
  message.value = '正在核验…'
  messageType.value = 'muted'
  try {
    const b = await adminApi.checkin(String(value || '').trim())
    last.value = b
    code.value = ''
    message.value = '签到已记录'
    messageType.value = 'success'
    ElMessage.success('签到成功')
    await load()
  } catch (e) {
    message.value = e.message
    messageType.value = 'error'
  } finally {
    submitting.value = false
  }
}
function submit() {
  if (!code.value) {
    message.value = '请输入签到码'
    messageType.value = 'error'
    return
  }
  verify(code.value)
}
onMounted(() => {
  load()
  rosterTimer = setInterval(() => {
    if (!document.hidden && !loading.value) load()
  }, 30000)
})
onBeforeUnmount(() => clearInterval(rosterTimer))
</script>
<style scoped>
.front-desk {
  padding-bottom: 80px;
}
.eyebrow,
.panel-kicker {
  font: 700 13px var(--font-num);
  letter-spacing: 0.15em;
  color: var(--leather-hi);
}
.desk-date {
  color: var(--amber);
  font-size: 32px;
}
.desk-date span {
  font: 13px var(--font-body);
  color: var(--chalk-300);
}
.desk-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.3fr) minmax(300px, 0.7fr);
  gap: 22px;
}
.panel {
  background: var(--wood-800);
  border: var(--line);
  border-radius: var(--r-lg);
}
.verify {
  padding: 22px;
}
.verify-top,
.panel-head,
.success-card {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.verify h2,
.today h2 {
  margin: 7px 0 0;
}
.live-dot {
  font: 700 12px var(--font-num);
  letter-spacing: 0.08em;
  color: var(--clock);
  border: 1px solid color-mix(in srgb, var(--clock) 50%, transparent);
  border-radius: 20px;
  padding: 4px 9px;
}
.desk-reader {
  height: 270px;
  margin: 22px 0 16px;
  border-radius: 12px;
  background: var(--wood-900);
  display: grid;
  place-items: center;
  overflow: hidden;
}
.reader-hint {
  display: grid;
  justify-items: center;
  gap: 8px;
  color: var(--chalk-300);
}
.reader-hint .el-icon {
  color: var(--leather-hi);
}
.verify-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.or {
  color: var(--wood-400);
  font-size: 13px;
}
.code-input {
  width: 145px;
}
.verify-message {
  padding-top: 14px;
  text-align: center;
}
.verify-message.error {
  color: var(--foul);
}
.verify-message.success {
  color: var(--clock);
}
.today {
  padding: 22px;
}
.refresh {
  border: 0;
  background: none;
  color: var(--leather-hi);
  cursor: pointer;
}
.booking-list {
  margin-top: 16px;
  max-height: 347px;
  overflow: auto;
}
.booking-line {
  display: grid;
  grid-template-columns: 67px 1fr auto;
  gap: 10px;
  align-items: center;
  padding: 12px 0;
  border-bottom: var(--line);
  opacity: 0.65;
}
.booking-line.open {
  opacity: 1;
}
.booking-line.checked {
  opacity: 1;
  background: rgba(62, 207, 142, 0.06);
  padding-inline: 8px;
  border-radius: 8px;
}
.time {
  font-size: 25px;
  color: var(--chalk-50);
}
.time small {
  font-size: 16px;
  color: var(--chalk-300);
}
.booking-copy {
  display: grid;
  gap: 2px;
  min-width: 0;
}
.booking-copy b {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.booking-copy span,
.booking-state {
  color: var(--chalk-300);
  font-size: 12px;
}
.booking-state {
  white-space: nowrap;
}
.checked .booking-state {
  color: var(--clock);
}
.aside-state {
  min-height: 280px;
  display: grid;
  place-items: center;
  color: var(--chalk-300);
  font-size: 14px;
}
.success-card {
  margin-top: 22px;
  padding: 22px;
  align-items: center;
}
.success-icon {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--clock);
  color: var(--wood-900);
  font: 800 27px var(--font-num);
}
.success-card h2 {
  margin: 4px 0;
}
.success-card p {
  color: var(--chalk-300);
}
.desk-link {
  margin-left: auto;
  color: var(--leather-hi);
  white-space: nowrap;
}
@media (max-width: 780px) {
  .desk-grid {
    grid-template-columns: 1fr;
  }
  .success-card {
    align-items: flex-start;
    flex-wrap: wrap;
  }
  .desk-link {
    margin-left: 60px;
  }
}
.verify .gate-scanner {
  margin: 20px 0;
}
.verify-actions {
  justify-content: center;
}
.front-desk {
  max-width: none;
}
@media (max-width: 520px) {
  .desk-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .verify,
  .today {
    padding: 14px;
  }
}
</style>
