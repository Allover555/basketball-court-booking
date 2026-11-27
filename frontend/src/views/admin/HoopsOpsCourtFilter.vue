<template>
  <label class="ops-field">
    <span>场地</span>
    <select aria-label="场地" :value="modelValue" @change="$emit('update:modelValue', $event.target.value)">
      <option value="">{{ busy ? '正在加载场地…' : '全部场地' }}</option>
      <option v-if="modelValue && !courts.some(c => String(c.id) === modelValue)" :value="modelValue">场地 #{{ modelValue }}</option>
      <option v-for="court in courts" :key="court.id" :value="String(court.id)">{{ court.name }}</option>
    </select>
  </label>
  <div v-if="error" class="ops-filter-error" role="alert">场地选项加载失败：{{ error }} <button type="button" class="ops-btn is-sm" @click="load">重试</button></div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { adminApi } from '@/api'

defineProps({ modelValue: { type: String, default: '' } })
defineEmits(['update:modelValue'])
const courts = ref([])
const busy = ref(false)
const error = ref('')
async function load() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try { courts.value = await adminApi.courts() }
  catch (e) { error.value = e?.message || '请重试' }
  finally { busy.value = false }
}
onMounted(load)
</script>
