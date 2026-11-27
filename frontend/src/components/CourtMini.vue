<template>
  <svg class="mini" viewBox="0 0 320 180" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
    <defs>
      <pattern :id="pid" width="9" height="180" patternUnits="userSpaceOnUse">
        <rect width="9" height="180" :fill="outdoor ? '#2b5f86' : '#c98a4b'" />
        <rect width="1" height="180" :fill="outdoor ? 'rgba(255,255,255,.04)' : 'rgba(90,45,15,.25)'" />
      </pattern>
    </defs>
    <rect width="320" height="180" :fill="outdoor ? '#1f4d3a' : '#6b3f1d'" />
    <rect x="18" y="14" width="284" height="152" :fill="`url(#${pid})`" />
    <!-- 涂装 -->
    <g :fill="color" opacity="0.9">
      <rect x="18" y="65" width="58" height="50" />
      <rect x="244" y="65" width="58" height="50" />
      <circle cx="160" cy="90" r="18" />
    </g>
    <!-- 标线 -->
    <g fill="none" stroke="#fff" stroke-width="1.6" opacity="0.92">
      <rect x="18" y="14" width="284" height="152" />
      <path d="M160 14v152" />
      <circle cx="160" cy="90" r="18" />
      <rect x="18" y="65" width="58" height="50" />
      <rect x="244" y="65" width="58" height="50" />
      <circle cx="76" cy="90" r="18" />
      <circle cx="244" cy="90" r="18" />
      <path d="M18 23h44a68 68 0 0 1 0 134H18" />
      <path d="M302 23h-44a68 68 0 0 0 0 134h44" />
    </g>
    <g :stroke="'#ff5a1f'" stroke-width="2" fill="none">
      <circle cx="34" cy="90" r="4" />
      <circle cx="286" cy="90" r="4" />
    </g>
  </svg>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  color: { type: String, default: '#e8590c' },
  outdoor: { type: Boolean, default: false }
})
let seq = 0
const pid = computed(() => `plank-${props.outdoor ? 'o' : 'i'}-${props.color.replace('#', '')}-${++seq}`)
</script>

<style scoped>
.mini {
  width: 100%;
  height: 100%;
  display: block;
}
</style>
