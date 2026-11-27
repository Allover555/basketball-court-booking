<template>
  <section class="container scan-page">
    <router-link class="back" to="/my/bookings">← 我的预约</router-link>
    <header class="scan-head">
      <p class="kicker">ARRIVAL / 现场签到</p>
      <h1>扫一下，开打</h1>
      <p class="sub">
        对准场地入口的动态二维码。签到窗口会在开场前 {{ rules.checkinEarlyMinutes }} 分钟开启。
      </p>
    </header>
    <div class="scan-layout">
      <div class="scanner-shell panel">
        <GateScanner v-if="!result" :disabled="submitting" @decoded="submit" />
        <el-button v-else @click="reset">继续签到</el-button>
        <p v-if="status" class="scan-status" :class="statusType" role="status">{{ status }}</p>
      </div>
      <aside class="manual panel">
        <div class="manual-kicker">BACKUP ENTRY</div>
        <h2>没有摄像头？</h2>
        <p>
          把场地签到屏上的内容复制到这里。二维码每
          {{ rules.qrPeriodSeconds || 30 }} 秒刷新一次，过期后需要重新扫描。
        </p>
        <el-input v-model.trim="manual" placeholder="CK|场地ID|动态令牌" @keyup.enter="submitManual"
          ><template #prefix
            ><el-icon><Key /></el-icon></template></el-input
        ><el-button
          class="manual-btn"
          :loading="submitting"
          :disabled="result"
          type="primary"
          @click="submitManual"
          >提交签到码</el-button
        ><router-link class="help" to="/my/bookings">查看我的预约 →</router-link>
      </aside>
    </div>
    <div v-if="checked" class="checked panel">
      <div class="check-mark">✓</div>
      <div>
        <span class="kicker">CHECKED IN</span>
        <h2>签到成功，{{ checked.courtName }}</h2>
        <p>
          {{ checked.bookDate }} · {{ checked.startHour }}:00 - {{ checked.endHour }}:00 · 信用分已同步（最高
          100 分）
        </p>
      </div>
      <router-link class="ticket-link" :to="'/my/bookings/' + checked.id">查看入场券 →</router-link>
    </div>
  </section>
</template>
<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Key } from '@element-plus/icons-vue'
import GateScanner from '@/components/GateScanner.vue'
import { bookingApi } from '@/api'
import { useRulesStore } from '@/stores/rules'
import { useAuthStore } from '@/stores/auth'
const rules = useRulesStore(),
  auth = useAuthStore(),
  manual = ref(''),
  submitting = ref(false),
  status = ref(''),
  statusType = ref(''),
  checked = ref(null),
  result = ref(false)
async function submit(content) {
  if (result.value || submitting.value) return
  content = String(content || '')
    .trim()
    .toUpperCase()
  if (!/^CK\|[0-9]+\|[A-F0-9]{6}$/.test(content)) {
    status.value = '请扫场地入口的动态码，不是个人入场券。'
    statusType.value = 'error'
    return
  }
  submitting.value = true
  status.value = '正在核验签到…'
  statusType.value = 'muted'
  try {
    const b = await bookingApi.scanCheckin(content)
    checked.value = b
    result.value = true
    status.value = '签到成功'
    statusType.value = 'success'
    auth.refresh().catch(() => {})
    ElMessage.success('签到成功，祝你打得开心')
  } catch (e) {
    status.value = e.message
    statusType.value = 'error'
  } finally {
    submitting.value = false
  }
}
function submitManual() {
  if (!manual.value) {
    status.value = '请先输入动态签到内容'
    statusType.value = 'error'
    return
  }
  submit(manual.value)
}
function reset() {
  checked.value = null
  result.value = false
  manual.value = ''
  status.value = ''
  statusType.value = ''
}
</script>
<style scoped>
.scan-page {
  padding-block: 30px 80px;
}
.back {
  color: var(--chalk-300);
}
.back:hover,
.ticket-link {
  color: var(--leather-hi);
}
.scan-head {
  margin: 28px 0 26px;
}
.kicker,
.manual-kicker {
  font: 700 14px var(--font-num);
  letter-spacing: 0.17em;
  color: var(--leather-hi);
}
.scan-head h1 {
  margin: 8px 0;
  font-size: clamp(34px, 6vw, 64px);
}
.scan-head .sub {
  color: var(--chalk-300);
  max-width: 620px;
}
.scan-layout {
  display: grid;
  grid-template-columns: minmax(320px, 620px) minmax(250px, 340px);
  gap: 24px;
  align-items: start;
}
.panel {
  background: var(--wood-800);
  border: var(--line);
  border-radius: var(--r-lg);
}
.scanner-shell {
  padding: 16px;
}
.reader {
  min-height: 390px;
  border-radius: 12px;
  background: var(--wood-900);
  display: grid;
  place-items: center;
  overflow: hidden;
}
.reader.active {
  min-height: 390px;
}
.reader-empty {
  display: grid;
  justify-items: center;
  gap: 8px;
  color: var(--chalk-300);
}
.reader-empty b {
  color: var(--chalk-100);
}
.reader-empty .el-icon {
  color: var(--leather-hi);
}
.scan-actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  padding: 16px 0 2px;
}
.scan-status {
  text-align: center;
  padding: 8px;
}
.scan-status.error {
  color: var(--foul);
}
.scan-status.success {
  color: var(--clock);
}
.manual {
  padding: 25px;
}
.manual h2 {
  font-size: 26px;
  margin: 16px 0 8px;
}
.manual p {
  color: var(--chalk-300);
  font-size: 14px;
  line-height: 1.8;
  margin-bottom: 20px;
}
.manual-btn {
  width: 100%;
  margin-top: 12px;
}
.help {
  display: block;
  color: var(--chalk-300);
  font-size: 13px;
  margin-top: 24px;
}
.help:hover {
  color: var(--leather-hi);
}
.checked {
  margin-top: 22px;
  padding: 22px 26px;
  display: flex;
  align-items: center;
  gap: 16px;
}
.check-mark {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--clock);
  color: var(--wood-900);
  font: 800 28px var(--font-num);
}
.checked h2 {
  margin: 4px 0;
}
.checked p {
  color: var(--chalk-300);
}
.checked .ticket-link {
  margin-left: auto;
  white-space: nowrap;
}
@media (max-width: 760px) {
  .scan-layout {
    grid-template-columns: 1fr;
  }
  .reader,
  .reader.active {
    min-height: 300px;
  }
  .checked {
    align-items: flex-start;
    flex-wrap: wrap;
  }
  .checked .ticket-link {
    margin-left: 64px;
  }
}
</style>
