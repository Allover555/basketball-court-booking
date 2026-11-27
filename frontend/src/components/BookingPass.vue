<template>
  <article class="pass" :style="{ '--accent': booking.courtColor || 'var(--leather)' }">
    <!-- 票根上半：场次信息 -->
    <div class="stub">
      <div class="top">
        <span class="brand num">HOOPS</span>
        <BookingStatus :status="booking.status" />
      </div>
      <h3 class="court">{{ booking.courtName }}</h3>
      <p class="loc muted">{{ booking.courtLocation }}</p>

      <div class="when">
        <div>
          <div class="k">日期</div>
          <div class="v">{{ dateLabel(booking.bookDate) }}</div>
        </div>
        <div>
          <div class="k">时段</div>
          <div class="v num big">{{ hourLabel(booking.startHour) }}<span class="dash">–</span>{{ hourLabel(booking.endHour) }}</div>
        </div>
      </div>
    </div>

    <!-- 撕线 -->
    <div class="tear" aria-hidden="true"><i /><i /></div>

    <!-- 票根下半：二维码 -->
    <div class="qr-part">
      <div class="qr-box" :class="{ dim: !active }">
        <QrCode :value="booking.checkinCode" :size="qrSize" />
        <div v-if="!active" class="qr-mask">{{ inactiveText }}</div>
      </div>
      <div class="code-line">
        <span class="muted">签到码</span>
        <span class="code num">{{ booking.checkinCode }}</span>
        <el-button text size="small" :icon="DocumentCopy" aria-label="复制签到码" @click="copy" />
      </div>
      <p class="tip faint">{{ tipText }}</p>
    </div>
  </article>
</template>

<script setup>
import { computed } from 'vue'
import { ElMessage } from 'element-plus'
import { DocumentCopy } from '@element-plus/icons-vue'
import QrCode from './QrCode.vue'
import BookingStatus from './BookingStatus.vue'
import { dateLabel, hourLabel } from '@/utils/format'
import { useRulesStore } from '@/stores/rules'

const props = defineProps({
  booking: { type: Object, required: true },
  qrSize: { type: Number, default: 180 }
})

const rules = useRulesStore()
const active = computed(() => props.booking.status === 'BOOKED')
const inactiveText = computed(() => ({
  CHECKED_IN: '已签到',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  NO_SHOW: '已失效'
}[props.booking.status] || ''))

const tipText = computed(() => {
  if (!active.value) return '本次预约的二维码已不可用'
  if (props.booking.checkinOpen) return '到场后向前台出示二维码，或扫场地签到屏完成签到'
  return `开场前 ${rules.checkinEarlyMinutes} 分钟开放签到，开场 ${rules.noshowAfterMinutes} 分钟后未签到记为爽约`
})

async function copy() {
  try {
    await navigator.clipboard.writeText(props.booking.checkinCode)
    ElMessage.success('签到码已复制')
  } catch {
    ElMessage.info(props.booking.checkinCode)
  }
}
</script>

<style scoped lang="scss">
.pass {
  position: relative;
  width: 100%;
  max-width: 360px;
  background: var(--chalk-50);
  color: var(--wood-900);
  border-radius: 18px;
  overflow: hidden;
  box-shadow: 0 30px 60px rgba(0, 0, 0, 0.5);

  // 顶部主题色条，像球衣的肩线
  &::before {
    content: '';
    position: absolute;
    inset: 0 0 auto 0;
    height: 6px;
    background: var(--accent);
  }
}

.stub {
  padding: 24px 24px 18px;
  .top {
    display: flex;
    align-items: center;
    justify-content: space-between;
  }
  .brand {
    font-weight: 800;
    font-size: 18px;
    letter-spacing: 0.08em;
    color: var(--accent);
  }
  .court {
    margin-top: 14px;
    font-size: 24px;
    color: var(--wood-900);
  }
  .loc {
    font-size: 13px;
    color: #7a6a58 !important;
    margin-top: 2px;
  }
}

.when {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 28px;
  margin-top: 18px;
  .k {
    font-size: 12px;
    color: #8a7a66;
  }
  .v {
    font-size: 15px;
    font-weight: 600;
    margin-top: 2px;
  }
  .big {
    font-size: 26px;
    font-weight: 800;
    line-height: 1.1;
  }
  .dash {
    margin: 0 4px;
    color: #b0a08c;
  }
}

.tear {
  position: relative;
  height: 0;
  border-top: 2px dashed #d8cdbd;
  margin: 0 18px;
  i {
    position: absolute;
    top: -13px;
    width: 24px;
    height: 24px;
    border-radius: 50%;
    background: var(--wood-850);
    &:first-child {
      left: -32px;
    }
    &:last-child {
      right: -32px;
    }
  }
}

.qr-part {
  padding: 22px 24px 22px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.qr-box {
  position: relative;
  &.dim :deep(canvas) {
    filter: grayscale(1) opacity(0.25);
  }
}

.qr-mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: var(--font-title);
  font-size: 22px;
  color: var(--wood-800);
  transform: rotate(-12deg);
}

.code-line {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  font-size: 13px;
  .muted {
    color: #8a7a66 !important;
  }
  .code {
    font-size: 22px;
    font-weight: 800;
    letter-spacing: 0.12em;
  }
  :deep(.el-button) {
    color: #8a7a66;
  }
}

.tip {
  margin-top: 8px;
  font-size: 12px;
  text-align: center;
  color: #9a8a76 !important;
  max-width: 28ch;
  line-height: 1.5;
}
</style>
