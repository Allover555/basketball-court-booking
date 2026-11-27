<template>
  <div class="grid-wrap" :class="{ readonly, names: showNames }">
    <div class="grid" :style="{ '--cols': hours.length }" role="grid" :aria-label="`${date} 场地预约表`">
      <!-- 表头：时段 -->
      <div class="corner" role="columnheader">场地</div>
      <div
        v-for="h in hours"
        :key="'h' + h"
        class="hour-head"
        :class="{ peak: isPeakHour(h), now: isNowHour(h) }"
        role="columnheader"
      >
        <span class="num">{{ String(h).padStart(2, '0') }}</span>
      </div>

      <!-- 每块场地一行 -->
      <template v-for="row in rows" :key="row.court.id">
        <div class="court-cell" role="rowheader" :style="{ '--accent': row.court.themeColor }">
          <i class="swatch" />
          <div class="court-text">
            <router-link v-if="linkCourts" :to="`/courts/${row.court.id}`" class="name">{{ row.court.name }}</router-link>
            <span v-else class="name">{{ row.court.name }}</span>
            <span class="meta">
              {{ row.court.courtType === 'INDOOR' ? '室内' : '室外' }}
              <template v-if="row.court.status === 'MAINTAIN'"> · 维护中</template>
              <template v-else> · ¥{{ money(row.court.price) }}起</template>
            </span>
          </div>
        </div>
        <button
          v-for="cell in row.cells"
          :key="row.court.id + '-' + cell.hour"
          type="button"
          class="slot"
          :class="slotClass(row, cell)"
          :style="slotStyle(row, cell)"
          :disabled="!isInteractive(row, cell)"
          :aria-label="ariaOf(row, cell)"
          :aria-pressed="isSelected(row, cell)"
          @pointerdown="onDown(row, cell, $event)"
          @pointerenter="onEnter(row, cell)"
          @click="onClick(row, cell)"
        >
          <template v-if="showNames && cell.nickname && cell.hour === cell.startHour">
            <span class="who">{{ cell.nickname }}</span>
          </template>
          <template v-else-if="cell.state === 'FREE' && !readonly">
            <span class="price num">{{ money(cell.price) }}</span>
          </template>
          <template v-else-if="cell.state === 'MINE' && cell.hour === cell.startHour">
            <span class="who">我的</span>
          </template>
        </button>
      </template>
    </div>
  </div>
</template>

<script setup>
/**
 * 场地 × 时段预约网格。
 * 点选或按住拖动选择同一场地的连续空闲时段，最多 maxHours 小时。
 * 管理端 showNames 模式下，已预约格子显示预约人，点击触发 pick-booking 事件。
 */
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { dayjs, money } from '@/utils/format'

const props = defineProps({
  schedule: { type: Object, default: null },
  modelValue: { type: Object, default: null }, // { courtId, start, end }
  maxHours: { type: Number, default: 4 },
  peakFrom: { type: Number, default: 18 },
  readonly: { type: Boolean, default: false },
  showNames: { type: Boolean, default: false },
  linkCourts: { type: Boolean, default: true }
})
const emit = defineEmits(['update:modelValue', 'limit', 'pick-booking', 'blocked'])

const rows = computed(() => props.schedule?.rows || [])
const date = computed(() => props.schedule?.date)
const hours = computed(() => {
  const s = props.schedule
  if (!s) return []
  return Array.from({ length: s.maxHour - s.minHour }, (_, i) => s.minHour + i)
})

const isWeekend = computed(() => {
  const d = dayjs(date.value).day()
  return d === 0 || d === 6
})
const isPeakHour = (h) => isWeekend.value || h >= props.peakFrom
const isToday = computed(() => dayjs(date.value).isSame(dayjs(), 'day'))
const isNowHour = (h) => isToday.value && dayjs().hour() === h

const sel = computed(() => props.modelValue)
const isSelected = (row, cell) =>
  !!sel.value && sel.value.courtId === row.court.id && cell.hour >= sel.value.start && cell.hour < sel.value.end

function isInteractive(row, cell) {
  if (props.showNames) return cell.state === 'BOOKED' || cell.state === 'MINE'
  if (props.readonly) return false
  return cell.state === 'FREE' || cell.state === 'MINE'
}

function slotClass(row, cell) {
  const c = ['s-' + cell.state.toLowerCase()]
  if (cell.peak) c.push('is-peak')
  if (isSelected(row, cell)) {
    c.push('selected')
    if (cell.hour === sel.value.start) c.push('sel-start')
    if (cell.hour === sel.value.end - 1) c.push('sel-end')
  }
  // 同一订单的连续格子视觉上连成一段
  if ((cell.state === 'BOOKED' || cell.state === 'MINE') && cell.startHour != null) {
    if (cell.hour === cell.startHour) c.push('seg-start')
    if (cell.hour === cell.endHour - 1) c.push('seg-end')
  }
  return c
}

function slotStyle(row, cell) {
  return { '--accent': row.court.themeColor || 'var(--leather)', '--avatar': cell.avatarColor || 'var(--wood-500)' }
}

function ariaOf(row, cell) {
  const t = `${row.court.name} ${cell.hour}:00`
  const map = { FREE: `可预约，${money(cell.price)} 元`, BOOKED: '已被预约', MINE: '我的预约', PAST: '已过', CLOSED: '未开放' }
  return `${t} ${map[cell.state] || ''}${cell.nickname ? '，' + cell.nickname : ''}`
}

// ---------------------------------------------------------------- 选择交互

let dragging = null // { courtId, anchor }
let moved = false

function emitRange(row, a, b) {
  let start = Math.min(a, b)
  let end = Math.max(a, b) + 1
  // 不能跨越不可约格子：从锚点向外扩展到第一个阻断为止
  const free = new Set(row.cells.filter((c) => c.state === 'FREE').map((c) => c.hour))
  const anchor = a
  if (b >= a) {
    end = anchor + 1
    while (end <= Math.max(a, b) && free.has(end)) end++
    start = anchor
  } else {
    start = anchor
    while (start - 1 >= Math.min(a, b) && free.has(start - 1)) start--
    end = anchor + 1
  }
  if (end - start > props.maxHours) {
    if (b >= a) end = start + props.maxHours
    else start = end - props.maxHours
    emit('limit')
  }
  emit('update:modelValue', { courtId: row.court.id, start, end })
}

function onDown(row, cell, e) {
  if (props.readonly || props.showNames || cell.state !== 'FREE') return
  if (e.pointerType === 'mouse' && e.button !== 0) return
  dragging = { courtId: row.court.id, anchor: cell.hour, row }
  moved = false
}

function onEnter(row, cell) {
  if (!dragging || row.court.id !== dragging.courtId) return
  if (cell.hour !== dragging.anchor) moved = true
  emitRange(row, dragging.anchor, cell.hour)
}

function onUp() {
  dragging = null
}

function onClick(row, cell) {
  if (props.showNames) {
    if (cell.bookingId) emit('pick-booking', cell.bookingId)
    return
  }
  if (cell.state === 'MINE') {
    emit('pick-booking', cell.bookingId)
    return
  }
  if (cell.state !== 'FREE') {
    emit('blocked', cell)
    return
  }
  if (moved) {
    moved = false
    return
  }
  const s = sel.value
  // 点击：同场地相邻则扩展，已选中则缩回，否则新选
  if (s && s.courtId === row.court.id) {
    if (cell.hour === s.end && s.end - s.start < props.maxHours) {
      emit('update:modelValue', { ...s, end: s.end + 1 })
      return
    }
    if (cell.hour === s.start - 1 && s.end - s.start < props.maxHours) {
      emit('update:modelValue', { ...s, start: s.start - 1 })
      return
    }
    if (cell.hour === s.end - 1 && s.end - s.start > 1) {
      emit('update:modelValue', { ...s, end: s.end - 1 })
      return
    }
    if (cell.hour === s.start && s.end - s.start > 1) {
      emit('update:modelValue', { ...s, start: s.start + 1 })
      return
    }
    if (s.end - s.start === 1 && cell.hour === s.start) {
      emit('update:modelValue', null)
      return
    }
    if (cell.hour === s.end || cell.hour === s.start - 1) { emit('limit'); return }
  }
  emit('update:modelValue', { courtId: row.court.id, start: cell.hour, end: cell.hour + 1 })
}

onMounted(() => window.addEventListener('pointerup', onUp))
onBeforeUnmount(() => window.removeEventListener('pointerup', onUp))
</script>

<style scoped lang="scss">
.grid-wrap {
  overflow-x: auto;
  overscroll-behavior-x: contain;
  -webkit-overflow-scrolling: touch;
  padding-bottom: 4px;
}

.grid {
  display: grid;
  grid-template-columns: minmax(168px, 200px) repeat(var(--cols), minmax(46px, 1fr));
  gap: 3px;
  min-width: max-content;
  user-select: none;
  touch-action: pan-x pan-y;
}

.corner,
.hour-head {
  position: sticky;
  top: 0;
  z-index: 2;
  background: var(--wood-850);
  font-size: 12px;
  color: var(--chalk-300);
  padding: 6px 0 8px;
}

.corner {
  left: 0;
  z-index: 3;
  padding-left: 4px;
}

.hour-head {
  text-align: center;
  .num {
    font-size: 16px;
    font-weight: 700;
    color: var(--chalk-300);
  }
  &.peak .num {
    color: var(--leather-hi);
  }
  &.now {
    .num {
      color: var(--amber);
    }
    &::after {
      content: '';
      display: block;
      width: 6px;
      height: 6px;
      margin: 3px auto 0;
      border-radius: 50%;
      background: var(--amber);
    }
  }
}

.court-cell {
  position: sticky;
  left: 0;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 10px;
  background: var(--wood-850);
  padding: 6px 12px 6px 4px;
  min-height: 54px;

  .swatch {
    width: 4px;
    align-self: stretch;
    border-radius: 2px;
    background: var(--accent);
  }
  .court-text {
    display: flex;
    flex-direction: column;
    min-width: 0;
  }
  .name {
    color: var(--chalk-50);
    font-weight: 600;
    font-size: 14px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  a.name:hover {
    color: var(--leather-hi);
  }
  .meta {
    font-size: 12px;
    color: var(--chalk-300);
  }
}

.slot {
  position: relative;
  border: none;
  padding: 0;
  min-height: 54px;
  border-radius: 6px;
  font-size: 12px;
  cursor: pointer;
  transition: background-color 0.15s, transform 0.15s var(--ease-out), box-shadow 0.15s;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;

  .price {
    font-size: 15px;
    font-weight: 600;
    color: var(--chalk-300);
    transition: color 0.15s;
  }
  .who {
    position: absolute;
    left: 8px;
    right: 4px;
    font-size: 12px;
    font-weight: 600;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    text-align: left;
    color: #fff;
    z-index: 1;
  }

  // 可约：空地板
  &.s-free {
    background: var(--wood-800);
    box-shadow: inset 0 0 0 1px var(--wood-600);
    &.is-peak {
      box-shadow: inset 0 0 0 1px var(--wood-500);
      .price {
        color: var(--chalk-100);
      }
    }
    &:hover {
      background: var(--wood-700);
      box-shadow: inset 0 0 0 1px var(--accent);
      .price {
        color: var(--chalk-50);
      }
    }
  }

  // 已被别人预约：斜线填充，像场边禁区的斜纹
  &.s-booked {
    background: repeating-linear-gradient(135deg, var(--wood-700) 0 6px, var(--wood-800) 6px 12px);
    cursor: not-allowed;
  }

  &.s-mine {
    background: color-mix(in srgb, var(--leather) 70%, var(--wood-800));
    cursor: pointer;
  }

  &.s-past {
    background: var(--wood-900);
    cursor: not-allowed;
  }

  &.s-closed {
    background: transparent;
    box-shadow: inset 0 0 0 1px var(--wood-700);
    cursor: not-allowed;
    &::after {
      content: '';
      position: absolute;
      width: 10px;
      height: 1px;
      background: var(--wood-500);
    }
  }

  &:disabled {
    cursor: not-allowed;
  }

  // 选中：皮革橙实心块，首尾圆角连成一段
  &.selected {
    background: var(--leather) !important;
    box-shadow: 0 6px 18px var(--leather-glow) !important;
    z-index: 1;
    .price {
      color: #fff !important;
    }
  }
}

// 管理端：同一订单的所有格子都用预约人头像色，点击查看订单
.names .slot.s-booked,
.names .slot.s-mine {
  background: color-mix(in srgb, var(--avatar) 42%, var(--wood-800));
  cursor: pointer;
  &:hover {
    background: color-mix(in srgb, var(--avatar) 60%, var(--wood-800));
  }
}

.grid-wrap:not(.readonly) .slot.s-free:active {
  transform: scale(0.96);
}

@media (hover: none) {
  .slot.s-free:hover {
    background: var(--wood-800);
  }
}
</style>
