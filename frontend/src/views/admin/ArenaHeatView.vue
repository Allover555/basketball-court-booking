<template>
  <header class="heat-head">
    <div>
      <p>COURT RADAR / 时段分析</p>
      <h3>{{ byCourt ? '场地利用率热力图' : '预约需求热力图' }}</h3>
    </div>
    <div class="modes" role="group" aria-label="热力图维度">
      <button type="button" :aria-pressed="byCourt" @click="byCourt = true">按场地</button
      ><button type="button" :aria-pressed="!byCourt" @click="byCourt = false">按星期</button>
    </div>
  </header>
  <template v-if="chart">
    <EChart
      :key="String(byCourt)"
      :option="chart"
      :height="height"
      role="img"
      :aria-label="byCourt ? '每块开放场地各小时的预约占用率' : '各星期同一小时的累计预约量'"
    />
    <p class="hint">
      {{
        byCourt
          ? '当前开放场地 · 已约天数 / 周期天数；空白为非营业时段。'
          : '每格为该星期与小时的预约量，颜色越亮需求越高。'
      }}
    </p>
  </template>
  <p v-else class="hint">所选周期暂无对应数据。</p>
</template>
<script setup>
import { computed, ref } from 'vue'
import EChart from '@/components/EChart.vue'
import { heatOption } from './arenaAnalytics'
const props = defineProps({
  snapshot: { type: Object, required: true },
  days: { type: Number, required: true },
  height: { type: String, required: true },
})
const byCourt = ref(true)
const chart = computed(() => {
  if (!byCourt.value) return props.snapshot.heat.max ? heatOption(props.snapshot.heat) : null
  const m = props.snapshot.occupancy
  if (!m?.courts?.length || !m.cells?.length) return null
  const opt = heatOption({ hours: m.hours, days: m.courts, cells: m.cells, max: 100 })
  opt.tooltip.renderMode = 'richText'
  opt.tooltip.formatter = ({ value: [x, y, rate, count] }) =>
    m.courts[y] + '  ' + m.hours[x] + '\n预约占用 ' + rate + '%（' + count + ' / ' + props.days + ' 天）'
  Object.assign(opt.yAxis.axisLabel, { width: 65, overflow: 'truncate', interval: 'auto' })
  if (m.courts.length > 9)
    opt.dataZoom = [
      { type: 'slider', yAxisIndex: 0, startValue: 0, endValue: 7, width: 8, right: 0, showDetail: false },
    ]
  return opt
})
</script>
<style scoped>
.heat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 9px;
}
.heat-head p {
  color: var(--leather-hi);
  font: 700 12px var(--font-num);
  letter-spacing: 0.11em;
}
.heat-head h3 {
  font-size: clamp(17px, 1.6vw, 23px);
  margin: 4px 0 0;
}
.modes {
  display: inline-flex;
  white-space: nowrap;
  border: var(--line);
  border-radius: 6px;
  overflow: hidden;
}
.modes button {
  border: 0;
  background: transparent;
  color: var(--chalk-300);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  padding: 4px 7px;
}
.modes button[aria-pressed='true'] {
  background: var(--wood-600);
  color: var(--chalk-50);
}
.hint {
  color: var(--chalk-300);
  font-size: 12px;
  line-height: 1.4;
  margin-top: 5px;
}
</style>
