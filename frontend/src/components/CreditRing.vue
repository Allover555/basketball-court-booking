<template>
  <div class="ring" :style="{ width: size + 'px', height: size + 'px' }">
    <svg :viewBox="`0 0 ${size} ${size}`" aria-hidden="true">
      <circle :cx="c" :cy="c" :r="r" class="track" :stroke-width="stroke" />
      <circle
        ref="arc"
        :cx="c"
        :cy="c"
        :r="r"
        class="arc"
        :stroke="color"
        :stroke-width="stroke"
        :stroke-dasharray="len"
        :stroke-dashoffset="offset"
        :transform="`rotate(-90 ${c} ${c})`"
      />
    </svg>
    <div class="center">
      <span class="num score" :style="{ color }">{{ shown }}</span>
      <span class="label">{{ level }}</span>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import gsap from 'gsap'
import { creditColor, creditLevel } from '@/utils/format'

const props = defineProps({
  score: { type: Number, default: 100 },
  size: { type: Number, default: 140 },
  stroke: { type: Number, default: 10 }
})

const c = computed(() => props.size / 2)
const r = computed(() => props.size / 2 - props.stroke)
const len = computed(() => 2 * Math.PI * r.value)
const color = computed(() => creditColor(props.score))
const level = computed(() => creditLevel(props.score))

const progress = ref(0)
const offset = computed(() => len.value * (1 - progress.value / 100))
const shown = computed(() => Math.round(progress.value))

function animate(to) {
  gsap.to(progress, { value: to, duration: 1.2, ease: 'power3.out' })
}

onMounted(() => animate(props.score))
watch(() => props.score, animate)
</script>

<style scoped lang="scss">
.ring {
  position: relative;
  flex-shrink: 0;
  svg {
    width: 100%;
    height: 100%;
  }
  .track {
    fill: none;
    stroke: var(--wood-700);
  }
  .arc {
    fill: none;
    stroke-linecap: round;
    transition: stroke 0.3s;
  }
  .center {
    position: absolute;
    inset: 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
  }
  .score {
    font-size: 44px;
    font-weight: 800;
    line-height: 1;
  }
  .label {
    font-size: 12px;
    color: var(--chalk-300);
    margin-top: 4px;
  }
}
</style>
