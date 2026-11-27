<template>
  <section class="ledger panel" aria-labelledby="ledger-heading">
    <header><div><p class="kicker">ACCOUNT / HISTORY</p><h2 id="ledger-heading">账户明细</h2></div>
      <div class="choices" role="group" aria-label="选择明细类型"><button v-for="tab in tabs" :key="tab.key" type="button" :aria-pressed="kind === tab.key" @click="kind = tab.key">{{ tab.label }}</button></div>
    </header>
    <div :aria-busy="busy">
      <p v-if="busy" class="state" role="status">正在读取明细…</p>
      <p v-else-if="error" class="state" role="alert">{{ error }} <el-button @click="load">重新加载明细</el-button></p>
      <p v-else-if="!rows.length" class="state">{{ isWallet ? '还没有余额变动。充值、支付和退款会记在这里。' : '信用分暂无变动。' }}</p>
      <ul v-else>
        <li v-for="row in rows" :key="row.id">
          <div class="log-title"><strong>{{ isWallet ? WALLET_TYPE[row.logType]?.label || '余额变动' : row.reason || '信用分变动' }}</strong>
            <p v-if="isWallet && row.remark">{{ row.remark }}</p><time :datetime="row.createdAt">{{ dayjs(row.createdAt).format('YYYY.MM.DD HH:mm') }}</time></div>
          <div class="amount"><b class="num" :class="{ incoming: (isWallet ? row.amount : row.delta) > 0 }">{{ isWallet ? signedMoney(row.amount) : `${row.delta > 0 ? '+' : ''}${row.delta} 分` }}</b>
            <small>{{ isWallet ? `变动后 ¥${money(row.balanceAfter)}` : `变动后 ${row.scoreAfter} 分` }}</small></div>
        </li>
      </ul>
      <nav v-if="total > size" aria-label="明细分页"><el-button :disabled="busy || page <= 1" @click="pages[kind]--">上一页</el-button><span>{{ page }} / {{ Math.ceil(total / size) }}</span><el-button :disabled="busy || page * size >= total" @click="pages[kind]++">下一页</el-button></nav>
    </div>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { userApi } from '@/api'
import { dayjs, money, WALLET_TYPE } from '@/utils/format'

const tabs = [{ key: 'wallet', label: '余额流水' }, { key: 'credit', label: '信用流水' }]
const kind = ref('wallet'), pages = reactive({ wallet: 1, credit: 1 })
const isWallet = computed(() => kind.value === 'wallet'), page = computed(() => pages[kind.value])
const rows = ref([]), total = ref(0), busy = ref(true), error = ref('')
const size = 6
let sequence = 0

function signedMoney(value) {
  const raw = String(value)
  return `${raw.startsWith('-') ? '−' : '+'}¥${money(raw.replace(/^-/, ''))}`
}
async function load() {
  const id = ++sequence
  error.value = ''; busy.value = true
  try {
    const result = await (isWallet.value ? userApi.walletLogs : userApi.creditLogs)(page.value, size)
    if (id !== sequence) return
    const last = Math.max(1, Math.ceil(result.total / size))
    if (page.value > last) { pages[kind.value] = last; return }
    rows.value = result.records; total.value = result.total
  } catch (e) {
    if (id === sequence) error.value = e.message || '明细未能加载。'
  } finally {
    if (id === sequence) busy.value = false
  }
}
watch([kind, page], ([key], previous) => {
  if (!previous || key !== previous[0]) total.value = 0
  load()
}, { immediate: true })
onBeforeUnmount(() => { ++sequence })
</script>

<style scoped>
.ledger { min-width: 0; padding: clamp(16px,2.5vw,28px); }.ledger header { display: flex; justify-content: space-between; flex-wrap: wrap; align-items: end; gap: 14px; padding-bottom: 16px; border-bottom: var(--line); }.kicker { color: var(--leather-hi); font: 700 13px var(--font-num); letter-spacing: .16em; margin-bottom: 5px; }.ledger h2 { font-size: 24px; }
.choices { display: flex; gap: 4px; }.choices button { padding: 7px 12px; background: transparent; border: var(--line-strong); color: var(--chalk-300); border-radius: var(--r-pill); cursor: pointer; }.choices button[aria-pressed=true] { background: var(--chalk-50); color: var(--wood-900); }
.state { padding: 30px 0; text-align: center; color: var(--chalk-300); }.ledger ul { list-style: none; margin: 0; padding: 0; }.ledger li { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 14px 0; border-bottom: 1px dashed var(--wood-600); }.ledger li:last-child { border-bottom: 0; }.log-title { min-width: 0; overflow-wrap: anywhere; }.log-title p, time, .amount small, nav { font-size: 13px; color: var(--chalk-300); }.amount { display: grid; justify-items: end; flex-shrink: 0; }.amount b { font-size: 22px; }.incoming { color: var(--clock); }nav { display: flex; align-items: center; justify-content: center; gap: 12px; padding-top: 14px; }
</style>
