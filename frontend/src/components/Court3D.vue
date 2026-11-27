<template>
  <div ref="wrap" class="court3d" :class="{ ready }">
    <canvas ref="canvas" />
    <div v-if="!ready && !failed" class="loading">球场搭建中…</div>
    <div v-if="failed" class="plan-fallback"><CourtMini :color="color" :outdoor="variant==='outdoor'"/><span>场地平面图 · 此设备未启用 3D</span></div>
    <div v-if="ready && controls" class="hint">拖动旋转 · 滚轮缩放 · 点一下投篮</div>
  </div>
</template>

<script setup>
/**
 * 程序化生成的 3D 篮球场：木地板纹理、FIBA 标线、篮架与篮网、看台灯光。
 * 不依赖任何外部模型文件，所有贴图用 canvas 绘制。
 * - variant: 'indoor'（枫木地板 + 室内灯）/ 'outdoor'（PU 地面 + 夜间高杆灯）
 * - color: 场地主题色，用于三分区和中圈的涂装
 * - autoRotate: 首页 hero 使用缓慢自转
 */
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import gsap from 'gsap'
import CourtMini from './CourtMini.vue'

const props = defineProps({
  variant: { type: String, default: 'indoor' },
  color: { type: String, default: '#e8590c' },
  autoRotate: { type: Boolean, default: false },
  controls: { type: Boolean, default: true },
  intro: { type: Boolean, default: true }
})

const wrap = ref()
const canvas = ref()
const ready = ref(false)
const failed = ref(false)

// FIBA 标准尺寸（米）
const L = 28
const W = 15

let renderer, scene, camera, orbit, raf, ro, ball, ballTween
let disposed = false
const disposables = []
const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches

function track(obj) {
  disposables.push(obj)
  return obj
}

// ---------------------------------------------------------------- 贴图

function floorTexture(variant, accent) {
  const PX = 64 // 每米像素
  const c = document.createElement('canvas')
  c.width = (L + 4) * PX
  c.height = (W + 4) * PX
  const g = c.getContext('2d')
  const ox = 2 * PX
  const oy = 2 * PX

  if (variant === 'indoor') {
    // 场外区域：深色
    g.fillStyle = '#5a3a22'
    g.fillRect(0, 0, c.width, c.height)
    // 枫木地板条
    const plankW = 0.08 * PX * 1.4
    for (let x = 0; x < c.width; x += plankW) {
      const tone = 168 + Math.floor(Math.random() * 26)
      g.fillStyle = `rgb(${tone + 34}, ${tone - 10}, ${tone - 72})`
      g.fillRect(x, 0, plankW, c.height)
      // 错缝
      let y = -Math.random() * 300
      while (y < c.height) {
        const len = 120 + Math.random() * 260
        g.fillStyle = 'rgba(60,30,10,0.22)'
        g.fillRect(x, y, plankW, 1.2)
        y += len
      }
      g.fillStyle = 'rgba(60,30,10,0.18)'
      g.fillRect(x, 0, 1, c.height)
    }
    // 木纹
    for (let i = 0; i < 900; i++) {
      g.strokeStyle = `rgba(110,60,20,${Math.random() * 0.07})`
      g.lineWidth = Math.random() * 1.5
      const x = Math.random() * c.width
      g.beginPath()
      g.moveTo(x, Math.random() * c.height)
      g.lineTo(x + (Math.random() - 0.5) * 4, Math.random() * c.height)
      g.stroke()
    }
    // 场外深色边框
    g.fillStyle = 'rgba(40,20,8,0.55)'
    g.fillRect(0, 0, c.width, oy)
    g.fillRect(0, c.height - oy, c.width, oy)
    g.fillRect(0, 0, ox, c.height)
    g.fillRect(c.width - ox, 0, ox, c.height)
  } else {
    // 室外 PU：场外深绿、场内蓝灰
    g.fillStyle = '#1f4d3a'
    g.fillRect(0, 0, c.width, c.height)
    g.fillStyle = '#2b5f86'
    g.fillRect(ox, oy, L * PX, W * PX)
    // 颗粒质感
    for (let i = 0; i < 26000; i++) {
      g.fillStyle = `rgba(255,255,255,${Math.random() * 0.04})`
      g.fillRect(Math.random() * c.width, Math.random() * c.height, 2, 2)
    }
  }

  const X = (m) => ox + m * PX
  const Y = (m) => oy + m * PX

  // 三分区与中圈涂装
  g.globalAlpha = variant === 'indoor' ? 0.85 : 0.9
  g.fillStyle = accent
  for (const side of [0, 1]) {
    // 禁区（4.9 x 5.8）
    const bx = side === 0 ? X(0) : X(L - 5.8)
    g.fillRect(bx, Y(W / 2 - 2.45), 5.8 * PX, 4.9 * PX)
  }
  g.beginPath()
  g.arc(X(L / 2), Y(W / 2), 1.8 * PX, 0, Math.PI * 2)
  g.fill()
  g.globalAlpha = 1

  // 标线
  g.strokeStyle = 'rgba(255,255,255,0.95)'
  g.lineWidth = 0.05 * PX
  g.strokeRect(X(0), Y(0), L * PX, W * PX)
  g.beginPath()
  g.moveTo(X(L / 2), Y(0))
  g.lineTo(X(L / 2), Y(W))
  g.stroke()
  g.beginPath()
  g.arc(X(L / 2), Y(W / 2), 1.8 * PX, 0, Math.PI * 2)
  g.stroke()

  for (const side of [0, 1]) {
    const dir = side === 0 ? 1 : -1
    const base = side === 0 ? 0 : L
    const hoopX = base + dir * 1.575
    // 禁区
    g.strokeRect(side === 0 ? X(0) : X(L - 5.8), Y(W / 2 - 2.45), 5.8 * PX, 4.9 * PX)
    // 罚球圈
    g.beginPath()
    g.arc(X(base + dir * 5.8), Y(W / 2), 1.8 * PX, 0, Math.PI * 2)
    g.stroke()
    // 三分线：两侧直线 + 6.75m 弧
    const r = 6.75
    const yTop = W / 2 - 6.6
    const yBot = W / 2 + 6.6
    const ang = Math.asin(6.6 / r)
    const straight = hoopX + dir * r * Math.cos(ang)
    g.beginPath()
    g.moveTo(X(base), Y(yTop))
    g.lineTo(X(straight), Y(yTop))
    g.stroke()
    g.beginPath()
    g.moveTo(X(base), Y(yBot))
    g.lineTo(X(straight), Y(yBot))
    g.stroke()
    g.beginPath()
    if (side === 0) g.arc(X(hoopX), Y(W / 2), r * PX, -ang, ang)
    else g.arc(X(hoopX), Y(W / 2), r * PX, Math.PI - ang, Math.PI + ang)
    g.stroke()
    // 合理冲撞区
    g.beginPath()
    if (side === 0) g.arc(X(hoopX), Y(W / 2), 1.25 * PX, -Math.PI / 2, Math.PI / 2)
    else g.arc(X(hoopX), Y(W / 2), 1.25 * PX, Math.PI / 2, Math.PI * 1.5)
    g.stroke()
  }

  // 中圈 LOGO 字样
  g.save()
  g.translate(X(L / 2), Y(W / 2))
  g.fillStyle = 'rgba(255,255,255,0.92)'
  g.font = `800 ${0.95 * PX}px "Big Shoulders Display Variable", Impact, sans-serif`
  g.textAlign = 'center'
  g.textBaseline = 'middle'
  g.fillText('HOOPS', 0, 0)
  g.restore()

  const tex = track(new THREE.CanvasTexture(c))
  tex.colorSpace = THREE.SRGBColorSpace
  tex.anisotropy = 8
  return tex
}

function ballTexture() {
  const c = document.createElement('canvas')
  c.width = 512
  c.height = 256
  const g = c.getContext('2d')
  g.fillStyle = '#d9580f'
  g.fillRect(0, 0, 512, 256)
  for (let i = 0; i < 9000; i++) {
    g.fillStyle = `rgba(0,0,0,${Math.random() * 0.08})`
    g.fillRect(Math.random() * 512, Math.random() * 256, 1.5, 1.5)
  }
  g.strokeStyle = '#1a0d05'
  g.lineWidth = 6
  g.beginPath()
  g.moveTo(0, 128)
  g.lineTo(512, 128)
  g.moveTo(128, 0)
  g.lineTo(128, 256)
  g.moveTo(384, 0)
  g.lineTo(384, 256)
  g.stroke()
  g.beginPath()
  for (let x = 0; x <= 512; x += 4) {
    const y = 128 + Math.sin((x / 512) * Math.PI * 2) * 70
    x === 0 ? g.moveTo(x, y) : g.lineTo(x, y)
  }
  g.stroke()
  const tex = track(new THREE.CanvasTexture(c))
  tex.colorSpace = THREE.SRGBColorSpace
  return tex
}

// ---------------------------------------------------------------- 场景

function buildHoop(side) {
  const group = new THREE.Group()
  const dir = side === 0 ? 1 : -1
  const baseX = side === 0 ? -L / 2 : L / 2

  const steel = track(new THREE.MeshStandardMaterial({ color: '#2a2a2e', metalness: 0.7, roughness: 0.35 }))
  const padMat = track(new THREE.MeshStandardMaterial({ color: '#1c4fa0', roughness: 0.6 }))

  // 底座 + 立柱 + 伸臂
  const base = new THREE.Mesh(track(new THREE.BoxGeometry(1.6, 0.9, 1.4)), padMat)
  base.position.set(baseX - dir * 1.1, 0.45, 0)
  const pole = new THREE.Mesh(track(new THREE.CylinderGeometry(0.09, 0.11, 3.3, 16)), steel)
  pole.position.set(baseX - dir * 1.1, 2.4, 0)
  const arm = new THREE.Mesh(track(new THREE.BoxGeometry(1.3, 0.12, 0.12)), steel)
  arm.position.set(baseX - dir * 0.5, 3.6, 0)
  arm.rotation.z = dir * -0.35
  group.add(base, pole, arm)

  // 篮板（钢化玻璃）
  const board = new THREE.Mesh(
    track(new THREE.BoxGeometry(0.05, 1.05, 1.8)),
    track(new THREE.MeshPhysicalMaterial({ color: '#ffffff', transmission: 0.85, transparent: true, opacity: 0.45, roughness: 0.05, thickness: 0.05 }))
  )
  board.position.set(baseX + dir * 1.2, 3.35, 0)
  const frame = new THREE.Mesh(
    track(new THREE.EdgesGeometry(track(new THREE.BoxGeometry(0.05, 1.05, 1.8)))),
    track(new THREE.LineBasicMaterial({ color: '#ffffff' }))
  )
  frame.position.copy(board.position)
  const target = new THREE.Mesh(
    track(new THREE.EdgesGeometry(track(new THREE.BoxGeometry(0.06, 0.45, 0.59)))),
    track(new THREE.LineBasicMaterial({ color: '#ff5a1f' }))
  )
  target.position.set(baseX + dir * 1.2, 3.25, 0)
  group.add(board, frame, target)

  // 篮圈（高 3.05m）
  const rim = new THREE.Mesh(
    track(new THREE.TorusGeometry(0.225, 0.012, 10, 40)),
    track(new THREE.MeshStandardMaterial({ color: '#ff5a1f', metalness: 0.6, roughness: 0.3, emissive: '#5a1a00' }))
  )
  rim.rotation.x = Math.PI / 2
  rim.position.set(baseX + dir * 1.575, 3.05, 0)
  group.add(rim)

  // 篮网：锥形线框
  const net = new THREE.Mesh(
    track(new THREE.CylinderGeometry(0.225, 0.14, 0.42, 14, 4, true)),
    track(new THREE.MeshBasicMaterial({ color: '#f7f3ec', wireframe: true, transparent: true, opacity: 0.7 }))
  )
  net.position.set(baseX + dir * 1.575, 2.83, 0)
  group.add(net)

  group.traverse((o) => {
    if (o.isMesh) {
      o.castShadow = true
      o.receiveShadow = true
    }
  })
  return { group, rimPos: rim.position.clone() }
}

function init() {
  // 延迟初始化期间组件可能已被卸载（快速切换路由）
  if (disposed || !wrap.value || !canvas.value) return
  const w = wrap.value.clientWidth
  const h = wrap.value.clientHeight

  try {
    renderer = new THREE.WebGLRenderer({ canvas: canvas.value, antialias: true, alpha: true, powerPreference: 'high-performance' })
  } catch {
    failed.value = true
    return
  }
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))
  renderer.setSize(w, h, false)
  renderer.shadowMap.enabled = true
  renderer.shadowMap.type = THREE.PCFSoftShadowMap
  renderer.toneMapping = THREE.ACESFilmicToneMapping
  renderer.toneMappingExposure = props.variant === 'indoor' ? 1.05 : 1.15
  renderer.outputColorSpace = THREE.SRGBColorSpace

  scene = new THREE.Scene()
  scene.fog = new THREE.Fog('#0f0c09', 34, 70)

  camera = new THREE.PerspectiveCamera(40, w / h, 0.1, 200)
  camera.position.set(0, 26, 30)

  // 地板
  const floor = new THREE.Mesh(
    track(new THREE.PlaneGeometry(L + 4, W + 4)),
    track(new THREE.MeshStandardMaterial({
      map: floorTexture(props.variant, props.color),
      roughness: props.variant === 'indoor' ? 0.42 : 0.85,
      metalness: 0.0
    }))
  )
  floor.rotation.x = -Math.PI / 2
  floor.receiveShadow = true
  scene.add(floor)

  // 地面以外的暗色基座，给场地“落地”的感觉
  const plinth = new THREE.Mesh(
    track(new THREE.BoxGeometry(L + 4.4, 0.4, W + 4.4)),
    track(new THREE.MeshStandardMaterial({ color: '#14100c', roughness: 0.9 }))
  )
  plinth.position.y = -0.21
  scene.add(plinth)

  // 篮架
  const hoops = [buildHoop(0), buildHoop(1)]
  hoops.forEach((x) => scene.add(x.group))

  // 篮球
  ball = new THREE.Mesh(
    track(new THREE.SphereGeometry(0.24, 48, 32)),
    track(new THREE.MeshStandardMaterial({ map: ballTexture(), roughness: 0.65 }))
  )
  ball.castShadow = true
  ball.position.set(2.5, 0.24, 1.5)
  scene.add(ball)

  // 灯光
  scene.add(new THREE.HemisphereLight('#fff1dd', '#2a1a0e', props.variant === 'indoor' ? 0.55 : 0.35))
  const lights = props.variant === 'indoor'
    ? [[-8, 14, -5], [8, 14, -5], [-8, 14, 5], [8, 14, 5]]
    : [[-14, 12, -9], [14, 12, -9], [-14, 12, 9], [14, 12, 9]]
  lights.forEach(([x, y, z], i) => {
    const s = new THREE.SpotLight(props.variant === 'indoor' ? '#ffe2c0' : '#e8f1ff', props.variant === 'indoor' ? 260 : 420, 50, Math.PI / 4.5, 0.55, 1.6)
    s.position.set(x, y, z)
    s.target.position.set(x * 0.3, 0, z * 0.3)
    s.castShadow = i < 2
    s.shadow.mapSize.set(1024, 1024)
    s.shadow.bias = -0.0004
    scene.add(s, s.target)
    // 灯具
    const lamp = new THREE.Mesh(
      track(new THREE.CylinderGeometry(0.35, 0.5, 0.25, 16)),
      track(new THREE.MeshBasicMaterial({ color: '#fff6e8' }))
    )
    lamp.position.set(x, y, z)
    scene.add(lamp)
    if (props.variant === 'outdoor') {
      const pole = new THREE.Mesh(
        track(new THREE.CylinderGeometry(0.08, 0.12, y, 8)),
        track(new THREE.MeshStandardMaterial({ color: '#3a3a3a' }))
      )
      pole.position.set(x * 1.06, y / 2, z * 1.08)
      scene.add(pole)
    }
  })

  // 控制器
  orbit = new OrbitControls(camera, canvas.value)
  orbit.enabled = props.controls
  orbit.enableDamping = true
  orbit.dampingFactor = 0.06
  orbit.enablePan = false
  orbit.minDistance = 12
  orbit.maxDistance = 48
  orbit.maxPolarAngle = Math.PI / 2.15
  orbit.autoRotate = props.autoRotate && !reduced
  orbit.autoRotateSpeed = 0.6
  orbit.target.set(0, 1.2, 0)

  // 点击场地：球从当前位置投向较近的篮筐
  if (props.controls) canvas.value.addEventListener('click', () => shoot(hoops))

  ro = new ResizeObserver(resize)
  ro.observe(wrap.value)

  ready.value = true

  // 入场：镜头从高空俯冲到斜侧视角
  const end = { x: 17, y: 11, z: 19 }
  if (props.intro && !reduced) {
    gsap.to(camera.position, { ...end, duration: 2.4, ease: 'power3.inOut', onUpdate: () => camera.lookAt(orbit.target) })
  } else {
    camera.position.set(end.x, end.y, end.z)
  }

  const tick = () => {
    if (disposed) return
    orbit.update()
    if (!ballTween || !ballTween.isActive()) ball.rotation.y += 0.004
    renderer.render(scene, camera)
    raf = requestAnimationFrame(tick)
  }
  tick()
}

/** 抛物线投篮动画 */
function shoot(hoops) {
  if (ballTween?.isActive()) return
  const from = ball.position.clone()
  const hoop = hoops.reduce((a, b) => (a.rimPos.distanceTo(from) < b.rimPos.distanceTo(from) ? a : b))
  const to = hoop.rimPos.clone()
  const peak = Math.max(to.y, from.y) + 2.8
  const state = { t: 0 }
  ballTween = gsap.timeline()
  ballTween
    .to(state, {
      t: 1,
      duration: reduced ? 0.01 : 1.1,
      ease: 'none',
      onUpdate: () => {
        const t = state.t
        ball.position.x = from.x + (to.x - from.x) * t
        ball.position.z = from.z + (to.z - from.z) * t
        // 二次贝塞尔高度
        ball.position.y = (1 - t) * (1 - t) * from.y + 2 * (1 - t) * t * peak + t * t * to.y
        ball.rotation.z -= 0.18
      }
    })
    // 穿网落地
    .to(ball.position, { y: 0.24, duration: reduced ? 0.01 : 0.55, ease: 'bounce.out' })
    // 滚回场内随机位置
    .to(ball.position, {
      x: (Math.random() - 0.5) * 12,
      z: (Math.random() - 0.5) * 8,
      duration: reduced ? 0.01 : 1.4,
      ease: 'power2.out'
    })
}

function resize() {
  if (!renderer || !wrap.value) return
  const w = wrap.value.clientWidth
  const h = wrap.value.clientHeight
  if (!w || !h) return
  renderer.setSize(w, h, false)
  camera.aspect = w / h
  camera.updateProjectionMatrix()
}

function teardown() {
  disposed = true
  cancelAnimationFrame(raf)
  ro?.disconnect()
  ballTween?.kill()
  orbit?.dispose()
  disposables.forEach((d) => d.dispose?.())
  disposables.length = 0
  renderer?.dispose()
  renderer?.forceContextLoss?.()
}

onMounted(() => {
  // 让首屏文字先出来，再初始化 WebGL
  requestAnimationFrame(() => setTimeout(init, 60))
})

watch(() => [props.variant, props.color], () => {
  teardown()
  disposed = false
  ready.value = false
  init()
})

onBeforeUnmount(teardown)
</script>

<style scoped lang="scss">
.court3d {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 280px;
  canvas {
    display: block;
    width: 100%;
    height: 100%;
    opacity: 0;
    transition: opacity 0.8s var(--ease-out);
    cursor: grab;
    &:active {
      cursor: grabbing;
    }
  }
  &.ready canvas {
    opacity: 1;
  }
  .loading {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    color: var(--chalk-300);
    font-size: 14px;
  }
  .hint {
    position: absolute;
    left: 50%;
    bottom: 14px;
    transform: translateX(-50%);
    font-size: 12px;
    color: var(--chalk-300);
    background: rgba(20, 16, 12, 0.7);
    border: var(--line);
    padding: 5px 12px;
    border-radius: var(--r-pill);
    pointer-events: none;
    white-space: nowrap;
    backdrop-filter: blur(6px);
  }
}
.plan-fallback{position:absolute;inset:0;display:grid;place-items:center;background:radial-gradient(ellipse at center,#50351f,#17110c 72%);overflow:hidden}.plan-fallback svg{width:min(74%,820px);height:auto;transform:perspective(800px) rotateX(37deg) rotateZ(-12deg);box-shadow:0 24px 54px #140d08}.plan-fallback span{position:absolute;right:12px;bottom:12px;color:var(--chalk-300);font-size:12px}
</style>
