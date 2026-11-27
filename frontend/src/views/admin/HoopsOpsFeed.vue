<template>
  <section class="ops-panel" :aria-label="title" :aria-busy="busy">
    <header class="ops-section-head">
      <div class="ops-inline"><h3>{{ title }}</h3><span v-if="!busy && !error" class="ops-count">{{ total }} {{ unit }}</span></div>
      <button type="button" class="ops-btn is-quiet is-sm" :disabled="busy" :aria-label="'刷新' + title" @click="reload"><el-icon><RefreshRight /></el-icon>刷新</button>
    </header>
    <slot name="filters" />
    <div v-if="busy" class="ops-state" role="status"><span class="ops-spinner" aria-hidden="true"></span>正在加载{{ title }}…</div>
    <div v-else-if="error" class="ops-state" role="alert"><strong>未能加载{{ title }}</strong><p>{{ error }}</p><button type="button" class="ops-btn" @click="reload">重新加载</button></div>
    <div v-else-if="!rows.length" class="ops-state" role="status"><strong>{{ empty }}</strong><p>{{ hint }}</p><slot name="empty-action" /></div>
    <slot v-else :rows="rows" :data="data" />
    <nav v-if="paged && !error && total > 0" class="ops-pager" :aria-label="title + '分页'">
      <label class="ops-page-size">每页<select aria-label="每页条数" :value="size" :disabled="busy" @change="changeSize($event.target.value)"><option v-for="n in [10, 20, 50]" :key="n" :value="n">{{ n }} 条</option></select></label>
      <div class="ops-inline">
        <button type="button" class="ops-btn is-sm" :disabled="busy || page <= 1" @click="go(page - 1)">上一页</button>
        <span class="ops-page-position" aria-live="polite">{{ page }} / {{ pages }}</span>
        <button type="button" class="ops-btn is-sm" :disabled="busy || page >= pages" @click="go(page + 1)">下一页</button>
      </div>
    </nav>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, shallowRef, watch } from 'vue'

const props = defineProps({
  title: { type: String, required: true }, unit: { type: String, default: '条' },
  empty: { type: String, required: true }, hint: { type: String, default: '' },
  load: { type: Function, required: true }, params: { type: Object, default: () => ({}) }, paged: Boolean,
  rowsOf: { type: Function, default: value => Array.isArray(value) ? value : value?.records }
})
const data = shallowRef(null)
const rows = computed(() => (data.value && props.rowsOf(data.value)) || [])
const total = computed(() => props.paged ? Number(data.value?.total || 0) : rows.value.length)
const page = ref(1)
const size = ref(10)
const pages = computed(() => Math.max(1, Math.ceil(total.value / size.value)))
const busy = ref(false)
const error = ref('')
let revision = 0

async function reload() {
  const ticket = ++revision
  busy.value = true
  error.value = ''
  try {
    const params = { ...props.params }
    if (props.paged) Object.assign(params, { page: page.value, size: size.value })
    const result = await props.load(params)
    if (ticket !== revision) return
    if (!Array.isArray(props.rowsOf(result)) || (props.paged && !Number.isSafeInteger(result?.total))) throw Error('数据格式异常，请刷新重试。')
    if (props.paged) {
      const last = Math.max(1, Math.ceil(result.total / size.value))
      if (page.value > last) { page.value = last; return reload() }
    }
    data.value = result
  } catch (e) {
    if (ticket === revision) { error.value = e?.message || '请求失败，请重试。'; data.value = null }
  } finally {
    if (ticket === revision) busy.value = false
  }
}
function go(next) { page.value = next; return reload() }
function first() { return go(1) }
function changeSize(next) { size.value = Number(next); first() }
watch([() => props.params, () => props.load], () => { data.value = null; first() }, { deep: true, immediate: true })
onBeforeUnmount(() => { revision++ })
defineExpose({ reload, first })
</script>
