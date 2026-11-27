<template>
  <section class="container pass-page">
    <router-link class="back" to="/my/bookings">← 我的预约</router-link>
    <div class="page-head">
      <div>
        <p class="kicker">MATCH PASS / 入场凭证</p>
        <h1 data-art="TICKET">预约详情</h1>
      </div>
    </div>
    <p v-if="error" role="alert">{{ error }} <el-button text @click="load">重试</el-button></p>
    <div v-else-if="b" class="pass-layout">
      <BookingPass :booking="b" />
      <div class="match-sheet">
        <header>
          <BookingStatus :status="b.status" />
          <h2>{{ headline }}</h2>
          <p>{{ guidance }}</p>
        </header>
        <dl class="ledger">
          <div>
            <dt>预约单号</dt>
            <dd>{{ b.orderNo }}</dd>
          </div>
          <div>
            <dt>支付金额</dt>
            <dd>¥{{ money(b.amount) }} · 模拟余额</dd>
          </div>
          <div v-if="b.status === 'CANCELLED'">
            <dt>已退回余额</dt>
            <dd>¥{{ money(b.refundAmount) }}</dd>
          </div>
          <div>
            <dt>下单时间</dt>
            <dd>{{ stamp(b.createdAt) }}</dd>
          </div>
          <div v-if="b.checkinAt">
            <dt>签到时间</dt>
            <dd>{{ stamp(b.checkinAt) }}</dd>
          </div>
          <div v-if="b.cancelAt">
            <dt>取消时间</dt>
            <dd>{{ stamp(b.cancelAt) }}</dd>
          </div>
          <div v-if="b.remark">
            <dt>预约备注</dt>
            <dd>{{ b.remark }}</dd>
          </div>
        </dl>
        <div class="actions">
          <el-button
            v-if="b.status === 'BOOKED' && b.checkinOpen"
            type="primary"
            @click="router.push('/my/scan')"
            >扫描场地码签到</el-button
          ><el-button v-if="canReview" type="primary" @click="reviewOpen = true">评价场地</el-button
          ><el-tag v-if="b.reviewed" type="success">已评价</el-tag
          ><el-button v-if="b.status === 'BOOKED' && beforeStart" :loading="busy" @click="askCancel"
            >取消预约</el-button
          ><el-button
            v-if="b.status !== 'BOOKED'"
            @click="router.push({ path: '/book', query: { court: b.courtId } })"
            >再约这块场地</el-button
          >
        </div>
      </div>
    </div>
    <p v-else role="status">正在取票…</p>
    <el-dialog v-model="reviewOpen" title="这次打球体验如何？" width="min(420px, 92vw)" append-to-body>
      <p class="muted">给场地打分，供其他球友选场时参考。</p>
      <el-rate v-model="rating" size="large" aria-label="场地评分" /><el-input
        v-model="comment"
        type="textarea"
        :rows="3"
        maxlength="500"
        show-word-limit
        placeholder="地面、灯光或服务怎么样？（选填）"
      />
      <template #footer
        ><el-button @click="reviewOpen = false">返回</el-button
        ><el-button type="primary" :loading="busy" :disabled="!rating" @click="review"
          >提交评价</el-button
        ></template
      >
    </el-dialog>
  </section>
</template>
<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import BookingPass from '@/components/BookingPass.vue'
import BookingStatus from '@/components/BookingStatus.vue'
import { bookingApi } from '@/api'
import { dayjs, money } from '@/utils/format'
import { useRulesStore } from '@/stores/rules'
import { useAuthStore } from '@/stores/auth'
const route = useRoute(),
  router = useRouter(),
  rules = useRulesStore(),
  auth = useAuthStore()
const b = ref(null),
  error = ref(''),
  busy = ref(false),
  reviewOpen = ref(false),
  rating = ref(0),
  comment = ref(''),
  now = ref(Date.now())
const stamp = (v) => (v ? dayjs(v).format('YYYY-MM-DD HH:mm') : '—')
const beforeStart = computed(
  () =>
    b.value && dayjs(b.value.bookDate).startOf('day').add(b.value.startHour, 'hour').valueOf() > now.value,
)
const canReview = computed(
  () => b.value && ['CHECKED_IN', 'COMPLETED'].includes(b.value.status) && !b.value.reviewed,
)
const headline = computed(
  () =>
    ({
      BOOKED: b.value.checkinOpen ? '签到已开放' : '留好你的入场券',
      CHECKED_IN: '已核销，尽情打球',
      COMPLETED: '这一场已结束',
      CANCELLED: '场次已取消',
      NO_SHOW: '这次未能到场',
    })[b.value.status],
)
const guidance = computed(
  () =>
    ({
      BOOKED: '到场可出示左侧预约码给前台，也可以用手机扫描场地入口的动态码。',
      CHECKED_IN: '本次签到已经记录，无需重复核销。',
      COMPLETED: '可以给场地打个分，记录这次体验。',
      CANCELLED: '退款金额以余额流水为准，原入场码不再有效。',
      NO_SHOW: '信用变动可在个人中心查看。',
    })[b.value.status],
)
async function load() {
  try {
    b.value = await bookingApi.detail(route.params.id)
    error.value = ''
    now.value = Date.now()
  } catch (e) {
    error.value = e.message
  }
}
async function askCancel() {
  if (busy.value) return
  busy.value = true
  try {
    await load()
    if (error.value || b.value.status !== 'BOOKED') return
    await ElMessageBox.confirm(
      '现在取消，预计退回 ¥' +
        money(b.value.refundIfCancel) +
        (b.value.freeCancel ? '，不扣信用分。' : '，扣 ' + rules.lateCancelPenalty + ' 分信用分。') +
        ' 释放后，其他球友可以预约。',
      '取消这次预约？',
      { confirmButtonText: '确认取消预约', cancelButtonText: '保留预约', type: 'warning' },
    )
    b.value = await bookingApi.cancel(b.value.id)
    ElMessage.success('预约已取消')
    auth.refresh().catch(() => {})
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') await load()
  } finally {
    busy.value = false
  }
}
async function review() {
  if (busy.value || !rating.value) return
  busy.value = true
  try {
    await bookingApi.review({ bookingId: b.value.id, rating: rating.value, content: comment.value.trim() })
    reviewOpen.value = false
    await load()
    ElMessage.success('评价已发布')
  } catch {
  } finally {
    busy.value = false
  }
}
let timer
onMounted(() => {
  load()
  timer = setInterval(() => {
    now.value = Date.now()
    if (!document.hidden && !busy.value && b.value?.status === 'BOOKED') load()
  }, 30000)
})
onBeforeUnmount(() => clearInterval(timer))
</script>
<style scoped>
.pass-page {
  padding-block: 30px 80px;
}
.back,
.match-sheet p,
dt {
  color: var(--chalk-300);
}
.back:hover {
  color: var(--leather-hi);
}
.kicker {
  font: 700 14px var(--font-num);
  letter-spacing: 0.17em;
  color: var(--leather-hi);
  margin: 26px 0 7px;
}
.pass-layout {
  display: grid;
  grid-template-columns: minmax(270px, 360px) minmax(0, 1fr);
  gap: clamp(20px, 5vw, 78px);
  align-items: start;
}
.match-sheet {
  border-top: 3px solid var(--leather);
  padding-top: 22px;
}
.match-sheet h2 {
  margin: 10px 0;
  font-size: clamp(22px, 3vw, 34px);
}
.ledger {
  margin: 24px 0;
}
.ledger div {
  display: flex;
  justify-content: space-between;
  gap: 14px;
  padding: 12px 0;
  border-bottom: var(--line);
}
dd {
  margin: 0;
  text-align: right;
  overflow-wrap: anywhere;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.actions .el-button {
  margin: 0;
}
@media (max-width: 680px) {
  .pass-layout {
    grid-template-columns: 1fr;
  }
  .pass-layout > article {
    justify-self: center;
  }
  .match-sheet {
    margin-top: 10px;
  }
}
</style>
