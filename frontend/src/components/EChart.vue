<template>
  <div ref="el" class="chart" :style="{ height }" />
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch, markRaw } from 'vue'
import * as echarts from 'echarts'

const props = defineProps({
  option: { type: Object, required: true },
  height: { type: String, default: '300px' }
})

const el = ref()
let chart = null
let ro = null

// 统一的图表外观，与站点配色一致
const THEME = {
  color: ['#e8590c', '#ffb020', '#3ecf8e', '#5b9dff', '#a855f7', '#ec4899', '#14b8a6'],
  backgroundColor: 'transparent',
  textStyle: { color: '#a89a88', fontFamily: 'PingFang SC, Microsoft YaHei, sans-serif' },
  tooltip: {
    backgroundColor: '#f7f3ec',
    borderWidth: 0,
    textStyle: { color: '#14100c', fontSize: 13 },
    extraCssText: 'border-radius:8px;box-shadow:0 8px 24px rgba(0,0,0,.4);'
  },
  legend: { textStyle: { color: '#a89a88' } },
  categoryAxis: {
    axisLine: { lineStyle: { color: '#30271e' } },
    axisTick: { show: false },
    axisLabel: { color: '#a89a88' },
    splitLine: { show: false }
  },
  valueAxis: {
    axisLine: { show: false },
    axisLabel: { color: '#6b5a47' },
    splitLine: { lineStyle: { color: '#241d16' } }
  }
}
echarts.registerTheme('hoops', THEME)

onMounted(() => {
  chart = markRaw(echarts.init(el.value, 'hoops', { renderer: 'canvas' }))
  chart.setOption(props.option)
  ro = new ResizeObserver(() => chart?.resize())
  ro.observe(el.value)
})

watch(
  () => props.option,
  (opt) => chart?.setOption(opt, { notMerge: false, lazyUpdate: true }),
  { deep: true }
)

onBeforeUnmount(() => {
  ro?.disconnect()
  chart?.dispose()
  chart = null
})

defineExpose({ getChart: () => chart })
</script>

<style scoped>
.chart {
  width: 100%;
}
</style>
