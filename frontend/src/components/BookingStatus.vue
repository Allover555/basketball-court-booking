<template>
  <span class="status" :style="{ '--c': meta.color }">
    <i class="dot" />
    {{ meta.label }}
  </span>
</template>

<script setup>
import { computed } from 'vue'
import { BOOKING_STATUS } from '@/utils/format'

const props = defineProps({ status: { type: String, required: true } })
const meta = computed(() => BOOKING_STATUS[props.status] || { label: props.status, color: 'var(--chalk-300)' })
</script>

<style scoped lang="scss">
.status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 500;
  color: var(--c);
  white-space: nowrap;
  .dot {
    background: var(--c);
  }
}
</style>
