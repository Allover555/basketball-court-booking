import { defineStore } from 'pinia'
import { publicApi } from '@/api'

/** 预约规则从后端读取，前端校验和文案都以它为准 */
export const useRulesStore = defineStore('rules', {
  state: () => ({
    loaded: false,
    maxDaysAhead: 7,
    maxHours: 4,
    minCredit: 60,
    freeCancelHours: 2,
    lateCancelRefundPercent: 50,
    checkinEarlyMinutes: 60,
    noshowAfterMinutes: 30,
    peakFrom: 18,
    qrPeriodSeconds: 30,
    checkinReward: 2,
    noshowPenalty: 10,
    lateCancelPenalty: 5
  }),
  actions: {
    async load() {
      if (this.loaded) return
      try {
        const r = await publicApi.rules()
        Object.assign(this, r, { loaded: true })
      } catch {
        // 使用默认值
      }
    }
  }
})
