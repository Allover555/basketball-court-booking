<template>
  <main class="kiosk" :style="{ '--accent': court?.themeColor || 'var(--leather)' }">
    <header class="kiosk-head">
      <div class="brand">
        <span class="mark">H</span>
        <div><b>HOOPS</b><small>COURT CHECK-IN</small></div>
      </div>
      <div class="kiosk-tools">
        <el-select
          style="width: 170px"
          aria-label="选择场地"
          v-if="!route.params.courtId"
          v-model="courtId"
          placeholder="选择场地"
          @change="pick"
          ><el-option v-for="c in courts" :key="c.id" :label="c.name" :value="c.id" /></el-select
        ><span class="clock num">{{ now }}</span
        ><button type="button" @click="fullscreen">全屏</button
        ><router-link to="/admin">退出签到屏</router-link>
      </div>
    </header>
    <section v-if="loading" class="kiosk-loading">正在连接场地签到屏…</section>
    <section v-else-if="error" class="kiosk-loading">
      <h1>连接失败</h1>
      <p>{{ error }}</p>
      <button type="button" @click="load">重新连接</button>
    </section>
    <section v-else-if="qr" class="kiosk-body">
      <div class="qr-card">
        <div class="court-label"><i />{{ court?.name }}</div>
        <h1>到场后扫描签到</h1>
        <p>请使用 HOOPS 手机端扫描下方二维码</p>
        <div class="qr-frame">
          <QrCode v-if="remaining" :value="qr.content" :size="248" /><span v-else class="pending-code"
            >正在更新动态码…</span
          >
        </div>
        <div class="refresh">
          <span class="pulse" />二维码将在 <strong class="num">{{ remaining }}</strong> 秒后刷新
        </div>
        <small>手动签到内容</small><code class="manual-token" v-if="remaining">{{ qr.content }}</code>
      </div>
      <div class="live-board">
        <div class="board-title">
          <span>今日场次</span><span class="muted">{{ today.length }} 场</span>
        </div>
        <div v-if="!today.length" class="empty">今天还没有预约场次</div>
        <article v-for="b in today" :key="b.startHour" class="slot-card">
          <div class="slot-time num">{{ rangeLabel(b.startHour, b.endHour) }}</div>
          <div class="slot-info">
            <b>{{ statusLabel(b.status) }}</b>
          </div>
          <div class="slot-state" :class="{ checked_in: b.status === 'CHECKED_IN' }">
            {{
              { BOOKED: 'RESERVED', CHECKED_IN: 'ON COURT', COMPLETED: 'FINAL', NO_SHOW: 'MISSED' }[b.status]
            }}
          </div>
        </article>
      </div>
    </section>
    <footer class="kiosk-foot">
      <span>HOOPS / COURTSIDE CHECK-IN</span><span>每 {{ period }} 秒更新动态码</span>
    </footer>
  </main>
</template>
<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { adminApi } from '@/api'
import QrCode from '@/components/QrCode.vue'
import { dayjs, statusLabel, rangeLabel } from '@/utils/format'

const route = useRoute(),
  courts = ref([]),
  courtId = ref(Number(route.params.courtId) || null)
const qr = ref(null),
  loading = ref(true),
  fetching = ref(false),
  error = ref(''),
  clock = ref(Date.now()),
  expiry = ref(0)
const court = computed(() => qr.value?.court),
  today = computed(() => qr.value?.today || []),
  period = computed(() => qr.value?.period || 30)
const remaining = computed(() => Math.max(0, Math.ceil((expiry.value - clock.value) / 1000)))
const now = computed(() => dayjs(clock.value).format('HH:mm:ss'))
let serial = 0,
  timer,
  retryAt = 0,
  disposed = false
async function load() {
  const id = ++serial
  fetching.value = true
  error.value = ''
  try {
    if (!courts.value.length) courts.value = await adminApi.courts()
    if (disposed || id !== serial) return
    if (!courtId.value)
      courtId.value = courts.value.find((c) => c.status === 'OPEN')?.id || courts.value[0]?.id
    if (!courtId.value) throw new Error('请先在场地管理中添加场地')
    const sent = Date.now(),
      data = await adminApi.checkinQr(courtId.value)
    if (disposed || id !== serial) return
    qr.value = data
    expiry.value = sent + data.expiresIn * 1000
    clock.value = Date.now()
  } catch (e) {
    if (!disposed && id === serial) {
      error.value = e.message
      qr.value = null
      retryAt = Date.now() + 5000
    }
  } finally {
    if (id === serial) {
      loading.value = false
      fetching.value = false
    }
  }
}
function pick() {
  qr.value = null
  loading.value = true
  expiry.value = 0
  load()
}
function tick() {
  clock.value = Date.now()
  if (!document.hidden && !fetching.value && !remaining.value && clock.value >= retryAt) load()
}
function fullscreen() {
  if (!document.fullscreenElement) document.documentElement.requestFullscreen?.().catch(() => {})
  else document.exitFullscreen?.().catch(() => {})
}
watch(
  () => route.params.courtId,
  (v) => {
    courtId.value = Number(v) || null
    pick()
  },
)
onMounted(() => {
  load()
  timer = setInterval(tick, 500)
  document.addEventListener('visibilitychange', tick)
})
onBeforeUnmount(() => {
  disposed = true
  ++serial
  clearInterval(timer)
  document.removeEventListener('visibilitychange', tick)
})
</script>
<style scoped>
.kiosk {
  min-height: 100vh;
  background: radial-gradient(
      circle at 50% 0%,
      color-mix(in srgb, var(--accent) 15%, transparent),
      transparent 38%
    ),
    var(--wood-900);
  color: var(--chalk-50);
  padding: 24px 42px 18px;
  display: flex;
  flex-direction: column;
}
.kiosk-head,
.kiosk-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
}
.mark {
  display: grid;
  place-items: center;
  width: 39px;
  height: 39px;
  border: 2px solid var(--accent);
  border-radius: 50%;
  font: 800 23px var(--font-num);
  color: var(--accent);
}
.brand b {
  display: block;
  font: 800 23px var(--font-num);
  letter-spacing: 0.1em;
}
.brand small {
  display: block;
  color: var(--chalk-300);
  font-size: 10px;
  letter-spacing: 0.12em;
}
.kiosk-tools {
  display: flex;
  align-items: center;
  gap: 14px;
}
.kiosk-tools button,
.kiosk-tools a {
  border: var(--line);
  border-radius: 8px;
  background: var(--wood-800);
  padding: 8px 12px;
  color: var(--chalk-100);
  cursor: pointer;
}
.kiosk-tools a:hover,
.kiosk-tools button:hover {
  border-color: var(--accent);
}
.clock {
  font-size: 27px;
  color: var(--amber);
}
.kiosk-body {
  display: grid;
  grid-template-columns: minmax(320px, 520px) minmax(360px, 1fr);
  gap: clamp(22px, 5vw, 80px);
  align-items: center;
  justify-content: center;
  flex: 1;
  max-width: 1120px;
  width: 100%;
  margin: 20px auto;
}
.qr-card {
  text-align: center;
}
.court-label {
  color: var(--accent);
  font-weight: 700;
  letter-spacing: 0.08em;
}
.court-label i {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--accent);
  margin-right: 8px;
}
.qr-card h1 {
  font-size: clamp(28px, 4vw, 52px);
  margin: 16px 0 7px;
}
.qr-card p {
  color: var(--chalk-300);
}
.qr-frame {
  display: grid;
  place-items: center;
  background: var(--chalk-50);
  padding: 18px;
  border-radius: 16px;
  width: max-content;
  margin: 28px auto 16px;
  box-shadow:
    0 0 0 10px color-mix(in srgb, var(--accent) 18%, transparent),
    0 20px 80px rgba(0, 0, 0, 0.35);
}
.refresh {
  color: var(--chalk-300);
}
.refresh strong {
  color: var(--amber);
  font-size: 28px;
}
.pulse {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--clock);
  margin-right: 7px;
  box-shadow: 0 0 0 5px rgba(62, 207, 142, 0.12);
}
.qr-card > small {
  display: block;
  color: var(--wood-400);
  margin-top: 12px;
}
.live-board {
  border-top: 2px solid var(--accent);
  padding-top: 13px;
}
.board-title {
  display: flex;
  justify-content: space-between;
  font: 700 18px var(--font-title);
  margin-bottom: 12px;
}
.slot-card {
  display: grid;
  grid-template-columns: 100px 1fr auto;
  gap: 14px;
  align-items: center;
  border-bottom: var(--line);
  padding: 13px 8px;
}
.slot-time {
  font-size: 31px;
  color: var(--chalk-50);
}
.slot-time small {
  font-size: 19px;
  color: var(--chalk-300);
  margin-left: 4px;
}
.slot-info {
  display: grid;
  gap: 2px;
}
.slot-info span {
  font-size: 13px;
  color: var(--chalk-300);
}
.slot-state {
  font: 700 13px var(--font-num);
  letter-spacing: 0.08em;
  color: var(--chalk-300);
}
.slot-state.checked_in {
  color: var(--clock);
}
.empty,
.kiosk-loading {
  display: grid;
  place-items: center;
  min-height: 240px;
  color: var(--chalk-300);
  text-align: center;
}
.kiosk-loading button {
  margin-top: 16px;
  background: var(--accent);
  border: 0;
  border-radius: 8px;
  padding: 10px 18px;
  color: #fff;
}
.kiosk-foot {
  color: var(--wood-400);
  font: 12px var(--font-num);
  letter-spacing: 0.08em;
  margin-top: auto;
}
@media (max-width: 760px) {
  .kiosk {
    padding: 18px 16px;
  }
  .kiosk-head {
    align-items: flex-start;
  }
  .kiosk-tools {
    flex-wrap: wrap;
    justify-content: flex-end;
  }
  .clock {
    font-size: 20px;
  }
  .kiosk-body {
    grid-template-columns: 1fr;
  }
  .live-board {
    order: -1;
  }
  .kiosk-foot {
    font-size: 10px;
    margin-top: 18px;
  }
}
.manual-token {
  display: block;
  color: var(--chalk-100);
  user-select: all;
  letter-spacing: 0.09em;
}
.pending-code {
  min-height: 248px;
  display: grid;
  place-items: center;
  color: var(--wood-700);
}
.slot-card {
  grid-template-columns: minmax(118px, 1fr) 1fr auto;
}
.slot-time {
  font-size: 23px;
}
.live-board {
  max-height: 65vh;
  overflow: auto;
}
.kiosk-tools > * {
  flex-shrink: 0;
}
@media (max-width: 760px) {
  .live-board {
    order: 0;
  }
  .kiosk-head {
    flex-wrap: wrap;
  }
  .kiosk-tools {
    justify-content: flex-start;
  }
  .kiosk-body {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
