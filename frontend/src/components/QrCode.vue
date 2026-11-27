<template>
  <canvas ref="canvas" class="qr" :width="size" :height="size" :aria-label="`二维码：${value}`" role="img" />
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import QRCode from 'qrcode'

const props = defineProps({
  value: { type: String, required: true },
  size: { type: Number, default: 200 },
  dark: { type: String, default: '#14100c' },
  light: { type: String, default: '#f7f3ec' }
})

const canvas = ref()

function draw() {
  if (!canvas.value || !props.value) return
  QRCode.toCanvas(canvas.value, props.value, {
    width: props.size,
    margin: 4,
    errorCorrectionLevel: 'M',
    color: { dark: props.dark, light: props.light }
  })
}

onMounted(draw)
watch(() => [props.value, props.size], draw)
</script>

<style scoped>
.qr {
  display: block;
  border-radius: 8px;
  image-rendering: pixelated;
}
</style>
