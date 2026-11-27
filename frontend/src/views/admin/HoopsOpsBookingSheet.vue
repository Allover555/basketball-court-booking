<template>
  <el-drawer :model-value="modelValue != null" title="预约详情" size="min(510px, 100vw)" class="ops-overlay" append-to-body
    :show-close="!saving" :close-on-click-modal="!saving && !confirming" :close-on-press-escape="!saving" @close="close">
    <div v-if="loading" class="ops-state" role="status"><span class="ops-spinner"></span>正在读取订单…</div>
    <div v-else-if="readError" class="ops-state" role="alert"><strong>无法读取订单详情</strong><p>{{ readError }}</p><button type="button" class="ops-btn" @click="load">重新加载</button></div>
    <template v-else-if="booking">
      <header class="ops-ticket" :style="{ '--ticket-color': booking.courtColor || 'var(--leather)' }">
        <div class="ops-inline"><span class="ops-eyebrow">订单号</span><strong>{{ booking.orderNo }}</strong></div>
        <h3>{{ booking.courtName || '场地 #' + booking.courtId }}</h3>
        <p>{{ booking.bookDate }}　{{ rangeLabel(booking.startHour, booking.endHour) }}</p>
        <BookingStatus :status="booking.status" />
      </header>
      <dl class="ops-details">
        <div><dt>预约人</dt><dd>{{ booking.nickname || booking.username || '用户 #' + booking.userId }}</dd></div>
        <div><dt>账号</dt><dd>{{ booking.username || '—' }}</dd></div>
        <div><dt>实付金额</dt><dd>¥{{ money(booking.amount) }}</dd></div>
        <div><dt>已退金额</dt><dd>¥{{ money(booking.refundAmount) }}</dd></div>
        <div><dt>签到码</dt><dd>{{ booking.checkinCode || '—' }}</dd></div>
        <div><dt>下单时间</dt><dd>{{ time(booking.createdAt) }}</dd></div>
        <div v-if="booking.checkinAt"><dt>签到时间</dt><dd>{{ time(booking.checkinAt) }}</dd></div>
        <div v-if="booking.cancelAt"><dt>取消时间</dt><dd>{{ time(booking.cancelAt) }}</dd></div>
        <div v-if="booking.courtLocation" class="wide"><dt>场地位置</dt><dd>{{ booking.courtLocation }}</dd></div>
        <div class="wide"><dt>预约备注</dt><dd class="ops-preserve">{{ booking.remark || '无备注' }}</dd></div>
      </dl>
      <p v-if="actionError" class="ops-alert" role="alert">{{ actionError }}</p>
      <section v-if="booking.status === 'BOOKED'" class="ops-ticket-action">
        <template v-if="confirming">
          <h4>确认取消这笔预约？</h4>
          <p>订单 {{ booking.orderNo }} 的场地时段将被释放，<strong>¥{{ money(booking.amount) }}</strong> 将全额退回预约人余额，不扣信用分。此操作不能撤回。</p>
          <div class="ops-actions"><button type="button" class="ops-btn" :disabled="saving" @click="confirming = false">保留预约</button><button type="button" class="ops-btn is-danger" :disabled="saving" @click="cancelBooking">{{ saving ? '取消中…' : '确认取消并全额退款' }}</button></div>
        </template>
        <button v-else type="button" class="ops-btn is-danger" @click="confirming = true">管理员取消预约</button>
      </section>
    </template>
  </el-drawer>
</template>

<script setup>
import { onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import BookingStatus from '@/components/BookingStatus.vue'
import { adminApi } from '@/api'
import { dayjs, money, rangeLabel } from '@/utils/format'

const props = defineProps({ modelValue: { type: [Number, String], default: null } })
const emit = defineEmits(['update:modelValue', 'changed'])
const booking = shallowRef(null)
const loading = ref(false)
const saving = ref(false)
const confirming = ref(false)
const readError = ref('')
const actionError = ref('')
const time = value => value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '—'
let revision = 0
function close() { if (!saving.value) emit('update:modelValue', null) }
async function load() {
  const id = props.modelValue
  const token = ++revision
  booking.value = null
  readError.value = ''
  confirming.value = false
  loading.value = id != null
  if (id == null) return
  try {
    const result = await adminApi.booking(id)
    if (token === revision) booking.value = result
  } catch (e) {
    if (token === revision) readError.value = e?.message || '读取失败，请重试。'
  } finally {
    if (token === revision) loading.value = false
  }
}
async function cancelBooking() {
  if (saving.value || !confirming.value || booking.value?.status !== 'BOOKED') return
  const id = props.modelValue
  const token = revision
  saving.value = true
  actionError.value = ''
  try {
    const updated = await adminApi.cancelBooking(id)
    if (token !== revision) return
    booking.value = updated
    confirming.value = false
    ElMessage.success('预约已取消，全额退款已退回余额')
    emit('changed')
  } catch (e) {
    if (token === revision) {
      actionError.value = e?.message || '未能确认取消结果，请核对订单状态。'
      await load()
      emit('changed')
    }
  } finally { saving.value = false }
}
watch(() => props.modelValue, () => { actionError.value = ''; load() }, { immediate: true })
onBeforeUnmount(() => { revision++ })
</script>
