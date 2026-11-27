<template>
  <section class="container account">
    <header class="page-head"><div><p class="kicker">HOOPS / PLAYER CARD</p><h1 data-art="PLAYER">个人中心</h1></div><router-link class="text-leather" :to="{ name: 'my-bookings' }">我的预约 →</router-link></header>
    <p v-if="loading" role="status" class="state panel">正在读取账户…</p>
    <div v-else-if="error" class="state panel" role="alert"><h2>账户信息未能加载</h2><p>{{ error }}</p><el-button @click="loadProfile">重新加载账户</el-button></div>
    <div v-else-if="player" class="summary">
      <article class="identity panel" :style="{ '--accent': player.avatarColor || 'var(--leather)' }">
        <div class="identity-head"><UserAvatar :name="player.nickname" :color="player.avatarColor" :size="62" /><div><h2>{{ player.nickname }}</h2><p class="muted">@{{ player.username }}</p></div></div>
        <dl><div><dt>手机号</dt><dd>{{ player.phone || '未填写' }}</dd></div><div v-if="player.createdAt"><dt>加入时间</dt><dd>{{ dayjs(player.createdAt).format('YYYY.MM.DD') }}</dd></div></dl>
        <div class="actions"><el-button @click="dialog = 'edit'">编辑资料</el-button><el-button text @click="dialog = 'password'">修改密码</el-button></div>
      </article>
      <article class="balance panel"><div><p class="kicker">WALLET</p><h2>账户余额</h2></div><p class="balance-value num">¥{{ money(player.balance) }}</p>
        <p class="muted">可用于支付场地预约费用</p><el-button type="primary" @click="openRecharge">模拟充值</el-button></article>
      <article class="credit panel"><div><p class="kicker">CREDIT</p><h2>预约信用</h2></div>
        <div class="credit-body"><CreditRing :score="player.creditScore" :size="108" :stroke="8"/><div><p>{{ auth.creditLevel }}</p><p v-if="rules.loaded" class="muted">{{ player.creditScore < rules.minCredit ? '分数低于预约门槛，请联系场馆。' : `满 ${rules.minCredit} 分可预约场地。` }}</p></div></div>
      </article>
    </div>
    <div class="activity"><PlayerLedgerPanel :key="ledgerVersion" /><PlayerStatsPanel /></div>
    <PlayerAccountDialog v-if="dialog && player" :key="dialogKey" :kind="dialog" :user="player" :prefill="prefill" @dismiss="dismiss" @updated="updated" @password-changed="passwordChanged" @recharged="recharged" @check-wallet="checkWallet" />
  </section>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userApi } from '@/api'
import CreditRing from '@/components/CreditRing.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { useAuthStore } from '@/stores/auth'
import { useRulesStore } from '@/stores/rules'
import { dayjs, money } from '@/utils/format'
import PlayerAccountDialog from './PlayerAccountDialog.vue'
import PlayerLedgerPanel from './PlayerLedgerPanel.vue'
import PlayerStatsPanel from './PlayerStatsPanel.vue'

const route = useRoute(), router = useRouter(), auth = useAuthStore(), rules = useRulesStore()
const loading = ref(true), ready = ref(false), error = ref(''), ledgerVersion = ref(0)
const player = computed(() => ready.value ? auth.user : null)
const dialog = ref(''), prefill = ref(''), returnTo = ref(''), intent = ref(0)
const dialogKey = computed(() => `${dialog.value}:${intent.value}`)

async function loadProfile() {
  const token = auth.token
  loading.value = true; error.value = ''; ready.value = false
  try {
    const data = await userApi.me()
    if (auth.token !== token) return
    auth.setUser(data.user); auth.creditLevel = data.creditLevel; ready.value = true
  } catch (e) { error.value = e.message || '账户信息未能加载。' }
  finally { loading.value = false }
}

// URL query values are already decoded by Vue Router. Only the local booking calendar is a valid return target.
function localBookingTarget(value) {
  if (typeof value !== 'string' || !/^\/book(?:[?#]|$)/.test(value) || /[\\\u0000-\u001f\u007f]/.test(value)) return ''
  const resolved = router.resolve(value)
  return resolved.name === 'book' && resolved.path === '/book' ? resolved.fullPath : ''
}
function openRecharge() {
  prefill.value = ''; returnTo.value = ''; dialog.value = 'recharge'; intent.value++
}
watch(() => [route.name, route.query.recharge, route.query.returnTo], ([name, amount, back]) => {
  if (name !== 'profile' || amount === undefined) return
  prefill.value = typeof amount === 'string' ? amount : ''
  returnTo.value = localBookingTarget(back)
  dialog.value = 'recharge'; intent.value++
}, { immediate: true })
function clearIntentQuery() {
  if (route.name !== 'profile' || route.query.recharge === undefined) return
  const query = { ...route.query }
  delete query.recharge; delete query.returnTo
  router.replace({ name: 'profile', query, hash: route.hash })
}
function dismiss() {
  if (dialog.value === 'recharge') clearIntentQuery()
  dialog.value = ''; prefill.value = ''; returnTo.value = ''
}
function updated(user) {
  auth.setUser(user); dismiss(); ElMessage.success('个人资料已保存')
}
function passwordChanged() {
  dismiss(); ElMessage.success('密码已更新，下次登录请使用新密码')
}
function recharged({ balance, amount }) {
  const target = returnTo.value
  auth.setUser({ ...auth.user, balance })
  ElMessage.success(`已充值 ¥${money(amount)}，余额 ¥${money(balance)}`)
  dialog.value = ''; prefill.value = ''; returnTo.value = ''
  if (target) { router.replace(target); return }
  clearIntentQuery(); ledgerVersion.value++
}
function checkWallet() {
  dismiss(); ledgerVersion.value++; loadProfile()
}
onMounted(() => { loadProfile(); if (!rules.loaded) rules.load() })
</script>

<style scoped>
.account { padding-block: clamp(26px,5vw,62px) 72px; }.kicker { color: var(--leather-hi); font: 700 13px var(--font-num); letter-spacing: .17em; margin-bottom: 6px; }.page-head a { font-weight: 650; }.summary { display: grid; grid-template-columns: minmax(0,1.3fr) repeat(2,minmax(0,1fr)); gap: 14px; }.summary article { min-width: 0; padding: clamp(16px,2.4vw,28px); }.summary h2 { font-size: 20px; }.identity { border-top: 3px solid var(--accent); }.identity-head,.credit-body,.actions { display: flex; align-items: center; gap: 12px; }.identity-head>div { min-width: 0; overflow-wrap: anywhere; }.identity-head h2 { font-size: 24px; }.summary dl { margin: 15px 0; display: grid; gap: 3px; }.summary dl>div { display: flex; gap: 10px; }.summary dt,.summary .muted { color: var(--chalk-300); font-size: 13px; }.summary dd { margin: 0; font-size: 14px; }.actions { flex-wrap: wrap; gap: 6px; }.actions .el-button { margin: 0; }.balance-value { color: var(--amber); font-size: clamp(30px,4vw,48px); font-weight: 750; line-height: 1.2; margin-top: 16px; overflow-wrap: anywhere; }.balance .el-button { margin-top: 12px; }.credit-body { margin-top: 18px; gap: 9px; }.activity { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); align-items: start; gap: 16px; margin-top: 24px; }.state { padding: 26px; color: var(--chalk-300); }.state h2 { font-size: 20px; }.state p { margin: 8px 0; }
@media(max-width:900px) { .summary { grid-template-columns: repeat(2,minmax(0,1fr)); }.identity { grid-column: 1/-1; }.activity { grid-template-columns: minmax(0,1fr); } }
@media(max-width:560px) { .summary { grid-template-columns: minmax(0,1fr); }.summary article { padding: 16px; }.balance { display: grid; grid-template-columns: 1fr auto; align-items: center; gap: 4px 12px; }.balance-value,.balance .el-button { margin: 0; }.credit { display: flex; justify-content: space-between; align-items: center; gap: 10px; }.credit-body { margin: 0; }.activity { margin-top: 16px; } }
@media(max-width:365px) { .credit { display: block; }.credit-body { margin-top: 8px; } }
</style>
