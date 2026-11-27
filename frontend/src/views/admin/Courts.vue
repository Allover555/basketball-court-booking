<template>
  <HoopsOpsFrame section="场地" title="场地管理" description="设置每块球场的营业时段、分时价格和开放状态。">
    <template #actions><button type="button" class="ops-btn is-primary" @click="openEditor()"><el-icon><Plus /></el-icon>新增场地</button></template>
    <HoopsOpsFeed ref="feed" title="全部场地" unit="块" :load="adminApi.courts" empty="还没有场地" hint="添加场地并设置开放时段后，即可用于预约。">
      <template #default="{ rows }"><div class="ops-card-grid">
        <article v-for="court in rows" :key="court.id" class="ops-card court-card">
          <div class="court-hero"><CourtMini :color="court.themeColor || '#ff6b1a'" :outdoor="court.courtType === 'OUTDOOR'" /><span class="court-status" :class="court.status.toLowerCase()">{{ COURT_STATUS[court.status]?.label || court.status }}</span></div>
          <div class="ops-card-top"><div><h4>{{ court.name }}</h4><p>{{ COURT_TYPE[court.courtType] }} · {{ court.location || '未填写位置' }}</p></div><span class="court-id">#{{ String(court.id).padStart(2, '0') }}</span></div>
          <dl class="court-prices"><div><dt>平峰价 / 小时</dt><dd>¥{{ money(court.price) }}</dd></div><div><dt>高峰价 / 小时</dt><dd>¥{{ money(court.peakPrice) }}</dd></div></dl>
          <p class="court-hours"><el-icon><Clock /></el-icon>{{ rangeLabel(court.openHour, court.closeHour) }}<span>{{ court.capacity }} 人</span></p>
          <div class="ops-actions"><button type="button" class="ops-btn" @click="openEditor(court)"><el-icon><EditPen /></el-icon>编辑配置</button><router-link class="ops-btn is-quiet" :to="{ name: 'kiosk', params: { courtId: court.id } }" target="_blank" rel="noopener">签到屏 ↗</router-link></div>
        </article>
      </div></template>
    </HoopsOpsFeed>
    <el-dialog v-model="editor" :title="editingId == null ? '新增场地' : '编辑场地配置'" width="min(620px, calc(100vw - 24px))" class="ops-overlay" append-to-body destroy-on-close
      :show-close="!saving" :close-on-click-modal="false" :close-on-press-escape="!saving">
      <form class="ops-form" @submit.prevent="save">
        <fieldset class="ops-form-grid" :disabled="saving">
          <label>场地名称<input v-model.trim="form.name" required maxlength="50" placeholder="例如：主馆 1 号场" /></label>
          <label>场地类型<select v-model="form.courtType"><option v-for="(label, key) in COURT_TYPE" :key="key" :value="key">{{ label }}</option></select></label>
          <label>场地位置<input v-model.trim="form.location" maxlength="100" placeholder="例如：主馆一层东侧" /></label>
          <label>地面材质<input v-model.trim="form.floorType" maxlength="20" placeholder="例如：实木地板" /></label>
          <label>平峰价（元/小时）<input v-model.trim="form.price" inputmode="decimal" required maxlength="11" placeholder="0.00" /></label>
          <label>高峰价（元/小时）<input v-model.trim="form.peakPrice" inputmode="decimal" required maxlength="11" placeholder="0.00" /></label>
          <p class="ops-form-hint wide">工作日 18:00 起、周末全天按高峰价计费。</p>
          <label>开场时间<select v-model.number="form.openHour"><option v-for="n in 24" :key="n" :value="n - 1">{{ hourLabel(n - 1) }}</option></select></label>
          <label>闭场时间<select v-model.number="form.closeHour"><option v-for="n in 24" :key="n" :value="n">{{ hourLabel(n) }}</option></select></label>
          <label>容纳人数<input v-model.number="form.capacity" type="number" min="1" max="2147483647" step="1" required /></label>
          <label>场地状态<select v-model="form.status"><option v-for="(meta, key) in COURT_STATUS" :key="key" :value="key">{{ meta.label }}</option></select></label>
          <p v-if="form.status !== 'OPEN'" class="ops-callout wide">此场地不接受新预约。已有订单不会自动取消，需要时请到预约订单中处理。</p>
          <label>设施标签<input v-model.trim="form.features" maxlength="200" placeholder="饮水机,更衣室,记分牌" /></label>
          <label>场地标识色<span class="color-field"><input v-model="form.themeColor" type="color" /><span>{{ form.themeColor }}</span></span></label>
          <label class="wide">场地介绍<textarea v-model.trim="form.description" rows="3" maxlength="500" /></label>
        </fieldset>
        <p v-if="formError" class="ops-alert" role="alert">{{ formError }}</p>
        <div class="ops-form-actions"><button type="button" class="ops-btn" :disabled="saving" @click="editor = false">放弃编辑</button><button type="submit" class="ops-btn is-primary" :disabled="saving">{{ saving ? '正在保存…' : '保存场地' }}</button></div>
      </form>
    </el-dialog>
  </HoopsOpsFrame>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { adminApi } from '@/api'
import CourtMini from '@/components/CourtMini.vue'
import { COURT_STATUS, COURT_TYPE, hourLabel, money, rangeLabel } from '@/utils/format'
import HoopsOpsFrame from './HoopsOpsFrame.vue'
import HoopsOpsFeed from './HoopsOpsFeed.vue'

const feed = ref(null)
const editingId = ref(null)
const editor = ref(false)
const saving = ref(false)
const formError = ref('')
const defaults = { name: '', courtType: 'INDOOR', floorType: '', location: '', description: '', features: '', price: '', peakPrice: '', openHour: 8, closeHour: 22, capacity: 10, themeColor: '#ff6b1a', status: 'OPEN' }
const form = reactive({ ...defaults })
function openEditor(court) {
  if (saving.value) return
  for (const key of Object.keys(defaults)) form[key] = court?.[key] ?? defaults[key]
  form.price = String(form.price)
  form.peakPrice = String(form.peakPrice)
  editingId.value = court?.id ?? null
  formError.value = ''
  editor.value = true
}
async function save() {
  if (saving.value) return
  const validPrice = /^(?:0|[1-9]\d{0,7})(?:\.\d{1,2})?$/
  formError.value = ''
  if (!form.name) formError.value = '请填写场地名称。'
  else if (!validPrice.test(form.price) || !validPrice.test(form.peakPrice)) formError.value = '价格须为非负金额，最多八位整数、两位小数。'
  else if (form.openHour >= form.closeHour) formError.value = '闭场时间必须晚于开场时间。'
  else if (!Number.isInteger(form.capacity) || form.capacity < 1) formError.value = '容纳人数必须为正整数。'
  if (formError.value) return
  saving.value = true
  try {
    // Only editable CourtReq fields are copied into this form. Decimal strings preserve cents for BigDecimal.
    const payload = { ...form, features: form.features.replaceAll('，', ',') }
    if (editingId.value == null) await adminApi.addCourt(payload)
    else await adminApi.updateCourt(editingId.value, payload)
    editor.value = false
    ElMessage.success('已保存场地配置')
    await feed.value?.reload()
  } catch (e) { formError.value = e?.message || '保存失败，请重试。' }
  finally { saving.value = false }
}
</script>

<style scoped>
.court-hero { position: relative; height: 116px; margin: -17px -17px 15px; overflow: hidden; background: var(--wood-900); }
.court-hero :deep(.mini) { opacity: .8; }
.court-status { position: absolute; top: 9px; right: 10px; padding: 3px 9px; border-radius: 5px; color: var(--chalk-100); background: var(--wood-900); font-size: 12px; }
.court-status.open { color: var(--clock); } .court-status.maintain { color: var(--amber); }
.court-id { color: var(--chalk-300); font: 700 17px var(--font-num); }
.court-prices { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin: 16px 0 10px; }
.court-prices dt { color: var(--chalk-300); font-size: 12px; }
.court-prices dd { margin: 0; color: var(--chalk-50); font: 650 24px var(--font-num); }
.court-hours { display: flex; align-items: center; gap: 7px; padding: 9px 0 13px; border-top: var(--line); }
.court-hours span { margin-left: auto; }
.color-field { display: flex; align-items: center; gap: 8px; } .color-field input { width: 46px; padding: 3px; }
</style>
