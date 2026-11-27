<template>
  <el-drawer :model-value="modelValue != null" title="用户档案" size="min(520px, 100vw)" class="ops-overlay" append-to-body
    :show-close="!saving" :close-on-click-modal="!saving" :close-on-press-escape="!saving" @close="close">
    <div v-if="loading" class="ops-state" role="status"><span class="ops-spinner"></span>正在读取用户档案…</div>
    <div v-else-if="readError" class="ops-state" role="alert"><strong>用户档案读取失败</strong><p>{{ readError }}</p><button type="button" class="ops-btn" @click="load">重新加载</button></div>
    <template v-else-if="user">
      <div class="ops-person"><UserAvatar :name="user.nickname || user.username" :color="user.avatarColor" :size="48" /><div><h3>{{ user.nickname || user.username }}</h3><p>{{ user.username }} · {{ user.role === 'ADMIN' ? '管理员' : '普通用户' }}</p></div></div>
      <dl class="ops-details">
        <div><dt>手机号</dt><dd>{{ user.phone || '未绑定' }}</dd></div><div><dt>注册日期</dt><dd>{{ time(user.createdAt) }}</dd></div>
        <div><dt>当前信用</dt><dd>{{ user.creditScore }} 分 · {{ detail.creditLevel }}</dd></div><div><dt>账户余额</dt><dd>¥{{ money(user.balance) }}</dd></div>
        <div v-if="detail.stats"><dt>累计预约</dt><dd>{{ detail.stats.totalBookings }} 笔</dd></div><div v-if="detail.stats"><dt>打球时长</dt><dd>{{ detail.stats.hours }} 小时</dd></div>
      </dl>
      <form class="ops-form user-edit" @submit.prevent="save">
        <h4>账号与信用调整</h4>
        <fieldset class="ops-form-grid" :disabled="saving">
          <label>账号状态<select v-model.number="form.status" :disabled="user.role === 'ADMIN'"><option :value="1">正常</option><option :value="0">已禁用</option></select></label>
          <label>目标信用分<input v-model.number="form.creditScore" type="number" min="0" max="100" step="1" required /></label>
          <p v-if="user.role === 'ADMIN'" class="ops-form-hint wide">管理员账号不能禁用。</p>
          <p v-if="disabling" class="ops-callout wide">禁用后，{{ user.nickname || user.username }} 将无法继续使用该账号。</p>
          <label class="wide">信用调整原因<input v-model.trim="form.reason" :disabled="!creditChanged" :required="creditChanged" maxlength="50" placeholder="调整信用分时必填，最多 50 字" /></label>
        </fieldset>
        <p v-if="formError" class="ops-alert" role="alert">{{ formError }}</p>
        <div class="ops-form-actions"><button class="ops-btn" type="button" :disabled="saving" @click="close">关闭</button><button type="submit" class="ops-btn" :class="disabling ? 'is-danger' : 'is-primary'" :disabled="saving || (!statusChanged && !creditChanged)">{{ saving ? '正在保存…' : disabling ? '确认禁用账号' : '保存调整' }}</button></div>
      </form>
      <section class="user-history"><h4>最近信用记录</h4><p v-if="!detail.creditLogs?.length" class="ops-form-hint">暂无信用记录。</p>
        <ul v-else><li v-for="log in detail.creditLogs" :key="log.id"><strong :style="{ color: log.delta > 0 ? 'var(--clock)' : 'var(--foul)' }">{{ log.delta > 0 ? '+' : '' }}{{ log.delta }}</strong><div>{{ log.reason }}<small>{{ time(log.createdAt) }} · 调整后 {{ log.scoreAfter }} 分</small></div></li></ul>
      </section>
    </template>
  </el-drawer>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { adminApi } from '@/api'
import { dayjs, money } from '@/utils/format'
import UserAvatar from '@/components/UserAvatar.vue'

const props = defineProps({ modelValue: { type: [Number, String], default: null } })
const emit = defineEmits(['update:modelValue', 'changed'])
const detail = shallowRef(null)
const user = computed(() => detail.value?.user)
const loading = ref(false)
const saving = ref(false)
const readError = ref('')
const formError = ref('')
const form = reactive({ status: 1, creditScore: 0, reason: '' })
const statusChanged = computed(() => !!user.value && user.value.role !== 'ADMIN' && form.status !== user.value.status)
const creditChanged = computed(() => !!user.value && form.creditScore !== user.value.creditScore)
const disabling = computed(() => statusChanged.value && form.status === 0)
const time = value => value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '—'
let revision = 0
function close() { if (!saving.value) emit('update:modelValue', null) }
async function load() {
  const id = props.modelValue
  const token = ++revision
  detail.value = null
  readError.value = ''
  formError.value = ''
  loading.value = id != null
  if (id == null) return
  try {
    const result = await adminApi.user(id)
    if (token !== revision) return
    detail.value = result
    Object.assign(form, { status: result.user.status, creditScore: result.user.creditScore, reason: '' })
  } catch (e) { if (token === revision) readError.value = e?.message || '读取失败，请重试。' }
  finally { if (token === revision) loading.value = false }
}
async function save() {
  if (!user.value || saving.value || (!statusChanged.value && !creditChanged.value)) return
  const payload = {}
  formError.value = ''
  if (statusChanged.value) payload.status = form.status
  if (creditChanged.value) {
    if (!Number.isInteger(form.creditScore) || form.creditScore < 0 || form.creditScore > 100) { formError.value = '请输入 0 至 100 的整数。'; return }
    if (!form.reason.trim() || form.reason.length > 50) { formError.value = '请填写 1 至 50 字的信用调整原因。'; return }
    Object.assign(payload, { creditScore: form.creditScore, reason: form.reason.trim() })
  }
  const token = revision
  saving.value = true
  try {
    await adminApi.updateUser(props.modelValue, payload)
    if (token !== revision) return
    ElMessage.success('已保存账号调整')
    emit('changed')
    await load()
  } catch (e) { if (token === revision) formError.value = e?.message || '保存失败，请重试。' }
  finally { saving.value = false }
}
watch(() => props.modelValue, load, { immediate: true })
onBeforeUnmount(() => { revision++ })
</script>

<style scoped>
.user-edit, .user-history { border-top: var(--line); margin-top: 16px; padding-top: 18px; }
.user-history h4 { margin-bottom: 12px; }
.user-history ul { margin: 0; padding: 0; list-style: none; }
.user-history li { display: grid; grid-template-columns: 42px 1fr; gap: 8px; padding: 9px 0; border-bottom: var(--line); overflow-wrap: anywhere; }
.user-history small { display: block; color: var(--chalk-300); }
</style>
