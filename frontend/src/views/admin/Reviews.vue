<template>
  <HoopsOpsFrame section="评价" title="评价管理" description="按场地和星级查阅反馈，核对评价内容后再移除违规记录。">
    <p v-if="actionError" class="ops-alert" role="alert">{{ actionError }}</p>
    <HoopsOpsFeed ref="feed" title="场地评价" paged :params="applied" :load="adminApi.reviews" empty="暂无符合条件的评价" hint="可以选择其他场地或星级，或重置筛选。">
      <template #filters>
        <form class="ops-toolbar" aria-label="筛选评价" @submit.prevent="apply">
          <HoopsOpsCourtFilter v-model="draft.courtId" />
          <label class="ops-field"><span>评分</span><select aria-label="评分" v-model="draft.rating"><option value="">全部星级</option><option v-for="n in [5, 4, 3, 2, 1]" :key="n" :value="n">{{ n }} 星</option></select></label>
          <div class="ops-actions"><button type="submit" class="ops-btn is-primary"><el-icon><Search /></el-icon>查询</button><button type="button" class="ops-btn is-quiet" @click="reset">重置</button></div>
        </form>
      </template>
      <template #default="{ rows }">
        <article v-for="review in rows" :key="review.id" class="review-row">
          <div class="review-meta"><div class="ops-person"><UserAvatar :name="review.nickname || '球员'" :color="review.avatarColor" :size="34" /><div class="ops-cell-stack"><strong>{{ review.nickname || '用户 #' + review.userId }}</strong><small>{{ review.courtName || '场地 #' + review.courtId }} · 预约 #{{ review.bookingId }}</small></div></div>
            <div class="review-rating"><span aria-hidden="true">{{ '★'.repeat(review.rating) }}<i>{{ '☆'.repeat(5 - review.rating) }}</i></span> {{ review.rating }} 分</div>
          </div>
          <p class="ops-preserve">{{ review.content || '（仅评分，未填写文字）' }}</p>
          <footer><time :datetime="review.createdAt">{{ review.createdAt ? dayjs(review.createdAt).format('YYYY-MM-DD HH:mm') : '—' }}</time><button type="button" class="ops-btn is-sm is-danger" :disabled="removing" @click="removeReview(review)">删除评价</button></footer>
        </article>
      </template>
    </HoopsOpsFeed>
  </HoopsOpsFrame>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import UserAvatar from '@/components/UserAvatar.vue'
import { dayjs } from '@/utils/format'
import HoopsOpsFrame from './HoopsOpsFrame.vue'
import HoopsOpsFeed from './HoopsOpsFeed.vue'
import HoopsOpsCourtFilter from './HoopsOpsCourtFilter.vue'

const feed = ref(null)
const draft = reactive({ courtId: '', rating: '' })
const applied = ref({})
const removing = ref(false)
const actionError = ref('')
function apply() { applied.value = Object.fromEntries(Object.entries(draft).filter(([, v]) => v !== '')); actionError.value = '' }
function reset() { Object.assign(draft, { courtId: '', rating: '' }); apply() }
async function removeReview(review) {
  if (removing.value) return
  removing.value = true; actionError.value = ''
  try {
    await ElMessageBox.confirm(`删除${review.nickname || '这位球员'}对${review.courtName || '该场地'}的 ${review.rating} 星评价（预约 #${review.bookingId}）？原评价不能恢复，球员可重新评价该订单。`, '删除评价？', {
      type: 'warning', confirmButtonText: '确认删除评价', cancelButtonText: '保留评价', closeOnClickModal: false
    })
    await adminApi.deleteReview(review.id)
    ElMessage.success('评价已删除')
    await feed.value?.reload()
  } catch (e) { if (e !== 'cancel' && e !== 'close') actionError.value = e?.message || '删除失败，请重试。' }
  finally { removing.value = false }
}
</script>

<style scoped>
.review-row { padding: 18px 22px; overflow-wrap: anywhere; }
.review-row + .review-row { border-top: var(--line); }
.review-meta, .review-row footer { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.review-rating { color: var(--amber); font-size: 13px; } .review-rating i { color: var(--chalk-300); font-style: normal; }
.review-row p { margin: 12px 0; } .review-row time { color: var(--chalk-300); font-size: 12px; }
</style>
