<template>
  <el-dialog v-model="visible" :title="titles[kind]" width="min(420px, calc(100vw - 32px))" align-center append-to-body :close-on-click-modal="!busy" :close-on-press-escape="!busy" :show-close="!busy" @closed="emit('dismiss')">
    <form id="player-account-form" class="account-form" novalidate @submit.prevent="submit">
      <template v-if="kind === 'edit'">
        <label for="player-nick">昵称</label><el-input id="player-nick" v-model="form.nickname" maxlength="16" show-word-limit autocomplete="nickname" />
        <label for="player-phone">手机号（选填）</label><el-input id="player-phone" v-model="form.phone" type="tel" maxlength="11" autocomplete="tel" />
        <label for="player-color">头像颜色</label><div class="color-row"><UserAvatar :name="form.nickname" :color="form.avatarColor" :size="38" /><input id="player-color" v-model="form.avatarColor" type="color" /></div>
      </template>
      <template v-else-if="kind === 'password'">
        <label for="player-old">原密码</label><el-input id="player-old" v-model="form.oldPassword" type="password" show-password autocomplete="current-password" />
        <label for="player-new">新密码</label><el-input id="player-new" v-model="form.newPassword" type="password" show-password autocomplete="new-password" placeholder="6 至 32 位" maxlength="32" />
        <label for="player-repeat">确认新密码</label><el-input id="player-repeat" v-model="form.confirm" type="password" show-password autocomplete="new-password" maxlength="32" />
      </template>
      <template v-else>
        <p class="notice">仅增加 HOOPS 内的预约余额，不会从银行卡或其他支付账户扣款。</p>
        <label for="player-amount">充值金额（元）</label><el-input id="player-amount" v-model="amount" inputmode="decimal" autocomplete="off" placeholder="1 至 5000 元，最多两位小数" :disabled="busy || uncertain" />
        <div class="presets" aria-label="快捷金额"><button v-for="n in ['50','100','200','500']" :key="n" type="button" :disabled="busy || uncertain" :aria-pressed="amount === n" @click="amount = n">¥{{ n }}</button></div>
        <p class="muted">当前余额 ¥{{ money(user.balance) }}</p>
      </template>
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    </form>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">取消</el-button>
      <el-button v-if="uncertain" type="primary" @click="emit('check-wallet')">核对余额与流水</el-button>
      <el-button v-else type="primary" native-type="submit" form="player-account-form" :loading="busy">{{ actions[kind] }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { userApi } from '@/api'
import UserAvatar from '@/components/UserAvatar.vue'
import { money } from '@/utils/format'

const props = defineProps({ kind: { type: String, required: true }, user: { type: Object, required: true }, prefill: { type: String, default: '' } })
const emit = defineEmits(['dismiss', 'updated', 'password-changed', 'recharged', 'check-wallet'])
const titles = { edit: '编辑资料', password: '修改密码', recharge: '模拟充值' }
const actions = { edit: '保存资料', password: '更新密码', recharge: '确认充值' }
const visible = ref(true), busy = ref(false), error = ref(''), uncertain = ref(false)
const amount = ref(props.prefill)
const form = reactive({ nickname: props.user.nickname, phone: props.user.phone || '', avatarColor: props.user.avatarColor || '#e8590c', oldPassword: '', newPassword: '', confirm: '' })

// Validate in cents and send a decimal string; never round an entered amount into range.
function decimalAmount(raw) {
  const match = /^(0|[1-9]\d{0,3})(?:\.(\d{1,2}))?$/.exec(raw.trim())
  if (!match) return null
  const fraction = (match[2] || '').padEnd(2, '0')
  const cents = Number(match[1]) * 100 + Number(fraction)
  return cents >= 100 && cents <= 500000 ? `${match[1]}.${fraction}` : null
}
async function submit() {
  if (busy.value || uncertain.value || !visible.value) return
  error.value = ''
  const nickname = form.nickname.trim(), phone = form.phone.trim(), decimal = decimalAmount(amount.value)
  if (props.kind === 'edit') {
    if (!nickname || nickname.length > 16) { error.value = '昵称请填写 1 至 16 个字。'; return }
    if (phone && !/^1\d{10}$/.test(phone)) { error.value = '请输入 11 位手机号，或留空。'; return }
  } else if (props.kind === 'password') {
    if (!form.oldPassword.trim()) { error.value = '请输入原密码。'; return }
    if (!form.newPassword.trim() || form.newPassword.length < 6 || form.newPassword.length > 32) { error.value = '新密码长度须为 6 至 32 位。'; return }
    if (form.newPassword !== form.confirm) { error.value = '两次输入的新密码不一致。'; return }
  } else if (!decimal) { error.value = '请输入 1 至 5000 元，最多保留两位小数。'; return }
  busy.value = true
  try {
    if (props.kind === 'edit') {
      const user = await userApi.updateProfile({ nickname, phone, avatarColor: form.avatarColor })
      if (!user || user.id !== props.user.id) throw new Error('没有收到更新后的账户资料，请刷新后核对。')
      emit('updated', user)
    } else if (props.kind === 'password') {
      await userApi.changePassword({ oldPassword: form.oldPassword, newPassword: form.newPassword })
      emit('password-changed')
    } else {
      const balance = await userApi.recharge(decimal)
      if (!/^\d+(?:\.\d{1,2})?$/.test(String(balance))) throw new Error('充值结果不明确')
      emit('recharged', { balance, amount: decimal })
    }
  } catch (e) {
    uncertain.value = props.kind === 'recharge' && (!e.code || e.code >= 500)
    error.value = uncertain.value ? '没有收到明确的充值结果，请先核对余额和流水，不要重复充值。' : e.message || '提交未成功，请重试。'
  } finally { busy.value = false }
}
</script>

<style scoped>
.account-form { display: grid; gap: 7px; min-width: 0; }.account-form label { margin-top: 8px; color: var(--chalk-100); font-size: 14px; }.account-form label:first-child { margin-top: 0; }.notice { padding: 10px 12px; border-left: 2px solid var(--amber); background: var(--wood-700); color: var(--chalk-100); }.color-row,.presets { display: flex; align-items: center; gap: 8px; }.color-row input { width: 64px; height: 32px; border: var(--line); background: transparent; cursor: pointer; }.presets { flex-wrap: wrap; margin: 3px 0; }.presets button { border: var(--line-strong); border-radius: var(--r-sm); background: var(--wood-700); color: var(--chalk-100); padding: 6px 10px; cursor: pointer; }.presets button[aria-pressed=true] { border-color: var(--leather); color: var(--leather-hi); }.account-form .muted { font-size: 13px; }.form-error { color: var(--amber); margin-top: 7px; }
</style>
