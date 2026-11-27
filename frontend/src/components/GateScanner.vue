<template>
  <div class="gate-scanner">
    <div class="viewport">
      <div :id="readerId" ref="host" class="video-host" />
      <div v-if="phase !== 'live'" class="finder" aria-hidden="true">
        <i /><b>QR</b><small>对准二维码</small>
      </div>
    </div>
    <div class="controls">
      <el-button v-if="phase === 'live'" @click="stop">关闭摄像头</el-button>
      <el-button
        v-else
        type="primary"
        :loading="phase === 'starting'"
        :disabled="disabled || phase !== 'idle'"
        @click="start"
        >打开摄像头</el-button
      >
      <el-button :disabled="disabled || phase !== 'idle'" @click="picker.click()">识别二维码图片</el-button>
      <input
        ref="picker"
        class="sr-only"
        type="file"
        accept="image/*"
        aria-label="选择二维码图片"
        @change="readImage"
      />
    </div>
    <p v-if="hint" class="hint" role="status">{{ hint }}</p>
  </div>
</template>
<script setup>
import { onBeforeUnmount, ref, useId } from 'vue'
const props = defineProps({ disabled: Boolean })
const emit = defineEmits(['decoded'])
const readerId = 'gate-' + useId().replace(/[^a-z0-9-]/gi, '-')
const host = ref(),
  picker = ref(),
  phase = ref('idle'),
  hint = ref('')
let reader,
  closed = false
async function makeReader() {
  const { Html5Qrcode, Html5QrcodeSupportedFormats } = await import('html5-qrcode')
  return closed
    ? null
    : new Html5Qrcode(readerId, { formatsToSupport: [Html5QrcodeSupportedFormats.QR_CODE], verbose: false })
}
async function release(device) {
  if (!device) return
  try {
    if (device.isScanning) await device.stop()
  } catch {
    /* Track fallback below. */
  }
  try {
    device.clear()
  } catch {
    /* An unmounted view does not need clearing. */
  }
}
async function stop() {
  if (phase.value !== 'live') return
  phase.value = 'stopping'
  const device = reader
  reader = null
  await release(device)
  if (!closed) phase.value = 'idle'
}
async function start() {
  if (props.disabled || phase.value !== 'idle') return
  hint.value = ''
  phase.value = 'starting'
  let device
  try {
    if (!navigator.mediaDevices?.getUserMedia) throw new Error('camera unavailable')
    device = await makeReader()
    if (!device) return
    reader = device
    await device.start(
      { facingMode: 'environment' },
      { fps: 8 },
      async (text) => {
        if (closed || phase.value !== 'live' || props.disabled) return
        await stop()
        if (!closed) emit('decoded', text)
      },
      () => {},
    )
    if (closed) {
      await release(device)
      return
    }
    phase.value = 'live'
  } catch {
    await release(device)
    reader = null
    if (!closed) {
      phase.value = 'idle'
      hint.value = '摄像头不可用。请允许摄像头权限，或选择图片、手动输入。'
    }
  }
}
async function readImage(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file || props.disabled || phase.value !== 'idle') return
  hint.value = ''
  phase.value = 'reading'
  let device
  try {
    device = await makeReader()
    if (!device) return
    const text = await device.scanFile(file, false)
    if (!closed) emit('decoded', text)
  } catch {
    if (!closed) hint.value = '没有识别到二维码，请选清晰完整的原图。'
  } finally {
    await release(device)
    if (!closed) phase.value = 'idle'
  }
}
onBeforeUnmount(() => {
  closed = true
  const tracks = host.value?.querySelector('video')?.srcObject?.getTracks() || []
  if (phase.value === 'live') void stop()
  tracks.forEach((track) => track.stop())
})
</script>
<style scoped>
.viewport {
  position: relative;
  display: grid;
  place-items: center;
  background: radial-gradient(ellipse at center, #30271e, #130f0b 70%);
  border: var(--line);
  border-radius: 12px;
  overflow: hidden;
  min-height: 245px;
}
.video-host {
  width: 100%;
  position: relative;
}
.video-host:deep(video) {
  width: 100%;
  max-height: 320px;
  object-fit: contain;
}
.finder {
  position: absolute;
  display: grid;
  place-content: center;
  text-align: center;
  width: 150px;
  height: 150px;
  background:
    linear-gradient(var(--leather-hi), var(--leather-hi)) left top/23px 2px no-repeat,
    linear-gradient(var(--leather-hi), var(--leather-hi)) left top/2px 23px no-repeat,
    linear-gradient(var(--leather-hi), var(--leather-hi)) right bottom/23px 2px no-repeat,
    linear-gradient(var(--leather-hi), var(--leather-hi)) right bottom/2px 23px no-repeat;
  color: var(--chalk-300);
  pointer-events: none;
}
.finder b {
  font: 800 40px var(--font-num);
  color: var(--chalk-50);
}
.finder small {
  font-size: 12px;
  letter-spacing: 2px;
}
.controls {
  margin-top: 16px;
  display: flex;
  gap: 8px;
  justify-content: center;
  flex-wrap: wrap;
}
.controls .el-button {
  margin: 0;
}
.hint {
  margin-top: 12px;
  text-align: center;
  color: var(--amber);
  font-size: 13px;
}
</style>
