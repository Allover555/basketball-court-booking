<template>
  <div class="date-strip" role="tablist" aria-label="选择日期">
    <button
      v-for="d in days"
      :key="d.value"
      type="button"
      role="tab"
      class="day"
      :class="{ active: d.value === modelValue, weekend: d.weekend }"
      :aria-selected="d.value === modelValue"
      @click="$emit('update:modelValue', d.value)"
    >
      <span class="wk">{{ d.week }}</span>
      <span class="num dd">{{ d.day }}</span>
      <span class="sub">{{ d.sub }}</span>
    </button>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { dayjs } from '@/utils/format'

const props = defineProps({
  modelValue: { type: String, required: true },
  count: { type: Number, default: 8 },
  start: { type: String, default: '' }
})
defineEmits(['update:modelValue'])

const days = computed(() => {
  const base = props.start ? dayjs(props.start) : dayjs()
  const today = dayjs().startOf('day')
  return Array.from({ length: props.count }, (_, i) => {
    const d = base.add(i, 'day')
    const diff = d.startOf('day').diff(today, 'day')
    const dow = d.day()
    return {
      value: d.format('YYYY-MM-DD'),
      week: diff === 0 ? '今天' : diff === 1 ? '明天' : '周' + '日一二三四五六'[dow],
      day: d.format('D'),
      sub: d.format('M月'),
      weekend: dow === 0 || dow === 6
    }
  })
})
</script>

<style scoped lang="scss">
.date-strip {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 4px;
  scrollbar-width: none;
  &::-webkit-scrollbar {
    display: none;
  }
}

.day {
  flex: 1 0 68px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 1px;
  padding: 10px 6px 9px;
  border-radius: var(--r-md);
  background: var(--wood-800);
  border: var(--line);
  color: var(--chalk-300);
  cursor: pointer;
  transition: background-color 0.2s, border-color 0.2s, color 0.2s, transform 0.2s var(--ease-out);

  .wk {
    font-size: 12px;
  }
  .dd {
    font-size: 28px;
    font-weight: 700;
    color: var(--chalk-50);
    line-height: 1.05;
  }
  .sub {
    font-size: 11px;
    color: var(--wood-400);
  }

  &.weekend .wk {
    color: var(--leather-hi);
  }

  &:hover {
    border-color: var(--wood-500);
    transform: translateY(-2px);
  }

  &.active {
    background: var(--chalk-50);
    border-color: var(--chalk-50);
    .wk,
    .sub {
      color: var(--wood-800);
    }
    .dd {
      color: var(--wood-900);
    }
  }
}
</style>
