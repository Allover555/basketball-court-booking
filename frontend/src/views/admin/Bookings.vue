<template>
  <HoopsOpsFrame section="订单" title="预约订单" description="查找场次、核对预约人和款项，或处理需要由场馆取消的预约。">
    <template #actions><router-link class="ops-btn" :to="{ name: 'admin-schedule' }"><el-icon><Calendar /></el-icon>场地排期</router-link></template>
    <HoopsOpsFeed ref="feed" title="订单明细" unit="笔" paged :load="adminApi.bookings" :params="applied"
      empty="没有找到预约订单" hint="可以放宽日期或状态，或用订单号、签到码、用户名和手机号查询。">
      <template #filters>
        <form class="ops-toolbar" aria-label="筛选预约订单" @submit.prevent="apply">
          <label class="ops-field grow-field"><span>关键词</span><input v-model.trim="draft.keyword" type="search" placeholder="订单号、签到码、姓名或手机号" /></label>
          <label class="ops-field"><span>订单状态</span><select aria-label="订单状态" v-model="draft.status"><option value="">全部状态</option><option v-for="(item, code) in BOOKING_STATUS" :key="code" :value="code">{{ item.label }}</option></select></label>
          <HoopsOpsCourtFilter v-model="draft.courtId" />
          <label class="ops-field"><span>预约日期</span><input v-model="draft.date" type="date" /></label>
          <div class="ops-actions"><button class="ops-btn is-primary" type="submit"><el-icon><Search /></el-icon>查询</button><button type="button" class="ops-btn is-quiet" @click="clear">重置</button></div>
        </form>
      </template>
      <template #default="{ rows }">
        <div class="ops-table-wrap"><table class="ops-table"><thead><tr><th>订单号</th><th>场地与使用时段</th><th>预约人</th><th>实付金额</th><th>状态</th><th><span class="sr-only">操作</span></th></tr></thead>
          <tbody><tr v-for="booking in rows" :key="booking.id">
            <td data-label="订单号"><strong class="ops-order-no">{{ booking.orderNo }}</strong></td>
            <td data-label="使用时段"><div class="ops-cell-stack"><strong>{{ booking.courtName || '场地 #' + booking.courtId }}</strong><small>{{ booking.bookDate }} · {{ rangeLabel(booking.startHour, booking.endHour) }}</small></div></td>
            <td data-label="预约人"><div class="ops-cell-stack"><span>{{ booking.nickname || booking.username || '用户 #' + booking.userId }}</span><small v-if="booking.username">{{ booking.username }}</small></div></td>
            <td data-label="实付金额"><div class="ops-cell-stack"><strong>¥{{ money(booking.amount) }}</strong><small v-if="booking.status === 'CANCELLED'">已退 ¥{{ money(booking.refundAmount) }}</small></div></td>
            <td data-label="状态"><BookingStatus :status="booking.status" /></td>
            <td class="ops-td-action"><button type="button" class="ops-btn is-sm" @click="detailId = booking.id">查看详情</button></td>
          </tr></tbody>
        </table></div>
      </template>
    </HoopsOpsFeed>
    <HoopsOpsBookingSheet v-model="detailId" @changed="feed?.reload()" />
  </HoopsOpsFrame>
</template>

<script setup>
import { reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { adminApi } from '@/api'
import BookingStatus from '@/components/BookingStatus.vue'
import { BOOKING_STATUS, dayjs, money, rangeLabel } from '@/utils/format'
import HoopsOpsFrame from './HoopsOpsFrame.vue'
import HoopsOpsFeed from './HoopsOpsFeed.vue'
import HoopsOpsCourtFilter from './HoopsOpsCourtFilter.vue'
import HoopsOpsBookingSheet from './HoopsOpsBookingSheet.vue'

const route = useRoute()
const router = useRouter()
const feed = ref(null)
const detailId = ref(null)
const empty = () => ({ keyword: '', status: '', courtId: '', date: '' })
const draft = reactive(empty())
const applied = ref({})
const text = value => String((Array.isArray(value) ? value[0] : value) ?? '').trim()
const nonEmpty = object => Object.fromEntries(Object.entries(object).filter(([, value]) => value !== ''))
function readQuery(query) {
  const date = text(query.date)
  const courtId = text(query.courtId)
  const status = text(query.status)
  return { keyword: text(query.keyword) || text(query.orderNo), status: Object.hasOwn(BOOKING_STATUS, status) ? status : '',
    courtId: /^\d+$/.test(courtId) ? courtId : '', date: /^\d{4}-\d{2}-\d{2}$/.test(date) && dayjs(date).format('YYYY-MM-DD') === date ? date : '' }
}
watch(() => route.query, query => {
  const criteria = readQuery(query)
  Object.assign(draft, criteria)
  applied.value = nonEmpty(criteria)
}, { immediate: true })
function apply() {
  const next = nonEmpty({ ...draft })
  const query = { ...route.query }
  for (const key of [...Object.keys(empty()), 'orderNo']) delete query[key]
  Object.assign(query, next)
  if (router.resolve({ path: route.path, query }).fullPath === route.fullPath) feed.value?.first()
  else router.replace({ path: route.path, query })
}
function clear() { Object.assign(draft, empty()); apply() }
</script>
