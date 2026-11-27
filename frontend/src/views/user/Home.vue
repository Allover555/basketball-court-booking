<template>
  <div class="home">
    <!-- ============================== Hero：3D 球场 + 今晚空场 -->
    <section class="hero">
      <div class="court-stage" aria-label="3D 篮球场">
        <Court3D variant="indoor" color="#c2410c" auto-rotate :controls="true" />
      </div>
      <div class="container hero-inner">
        <div class="hero-copy">
          <h1 ref="titleEl" class="hero-title">
            <span class="ln"><span class="w art-stroke">今晚</span></span>
            <span class="ln"><span class="w art-grad">约一场球</span></span>
            <svg class="swoosh" viewBox="0 0 400 30" aria-hidden="true">
              <path ref="swooshEl" pathLength="1" d="M8 22 C 96 29, 260 27, 348 12 C 362 9, 378 6, 392 7" />
            </svg>
          </h1>
          <p class="lede">
            <template v-if="stats.courts != null">{{ stats.courts }} 块</template>室内外场地，空闲时段实时可见。选好时间，扣款后拿到签到二维码，到场扫一下就能开打。
          </p>
          <div class="cta">
            <el-button type="primary" size="large" @click="router.push('/book')">查看空闲场地</el-button>
            <el-button size="large" @click="router.push('/courts')">浏览场地</el-button>
          </div>
        </div>

        <!-- 今晚空场：真实数据，记分牌风格 -->
        <aside class="tonight" aria-label="今晚 18 点后空闲时段">
          <div class="tonight-head">
            <span>今晚空场</span>
            <span class="faint num">{{ dayjs().format('MM/DD') }}</span>
          </div>
          <ul v-if="tonight.length">
            <li v-for="t in tonight" :key="t.court.id">
              <router-link :to="{ path: '/book', query: { date: today, court: t.court.id } }">
                <i class="swatch" :style="{ background: t.court.themeColor }" />
                <span class="name">{{ t.court.name }}</span>
                <span class="hours num">
                  <template v-if="t.free.length">{{ t.free.map((h) => h + ':00').slice(0, 3).join(' ') }}</template>
                  <template v-else><span class="faint">已约满</span></template>
                </span>
              </router-link>
            </li>
          </ul>
          <p v-else class="faint empty">{{ homeLoaded ? (schedule ? "今晚暂无开放场地" : "排期读取失败，可打开预约日历重试") : "正在读取场地排期…" }}</p>
          <p class="tonight-foot faint">18:00 后为高峰价，周末全天高峰价</p>
        </aside>
      </div>
    </section>

    <!-- ============================== 数据条 -->
    <section class="container strip" aria-label="场馆数据">
      <div v-for="s in statItems" :key="s.label" class="stat">
        <span class="v num" :data-to="s.value">{{ s.value == null ? "—" : s.display }}</span>
        <span class="k">{{ s.label }}</span>
      </div>
    </section>

    <!-- ============================== 场地 -->
    <section class="container block">
      <div class="block-head">
        <h2>场地</h2>
        <router-link to="/courts" class="more">全部场地</router-link>
      </div>
      <div class="courts">
        <router-link v-for="c in courts" :key="c.court.id" :to="`/courts/${c.court.id}`" class="court-card" :style="{ '--accent': c.court.themeColor }">
          <div class="cover" :class="c.court.courtType.toLowerCase()">
            <CourtMini :color="c.court.themeColor" :outdoor="c.court.courtType === 'OUTDOOR'" />
            <span v-if="c.court.status !== 'OPEN'" class="flag">维护中</span>
          </div>
          <div class="info">
            <div class="row1">
              <h3>{{ c.court.name }}</h3>
              <span v-if="c.rating" class="rating num"><el-icon><StarFilled /></el-icon>{{ c.rating }}</span>
            </div>
            <p class="muted small">{{ COURT_TYPE[c.court.courtType] }} · {{ c.court.floorType }} · {{ c.court.location }}</p>
            <p class="price">
              <span class="num">¥{{ money(c.court.price) }}</span>
              <span class="faint">/小时起，高峰 ¥{{ money(c.court.peakPrice) }}</span>
            </p>
          </div>
        </router-link>
      </div>
    </section>

    <!-- ============================== 怎么约：真实的先后顺序，所以用编号 -->
    <section class="container block how">
      <h2>从约场到开打</h2>
      <ol class="steps">
        <li>
          <span class="n num">1</span>
          <h3>选时段</h3>
          <p class="muted">在预约日历里按住拖动，选同一块场地的连续时段，最多 {{ rules.maxHours }} 小时。</p>
        </li>
        <li>
          <span class="n num">2</span>
          <h3>余额支付</h3>
          <p class="muted">从账户余额扣款。开场 {{ rules.freeCancelHours }} 小时前取消全额退回。</p>
        </li>
        <li>
          <span class="n num">3</span>
          <h3>到场签到</h3>
          <p class="muted">开场前 {{ rules.checkinEarlyMinutes }} 分钟起，扫场地签到屏或出示预约二维码。按时签到信用分 +{{ rules.checkinReward }}。</p>
        </li>
        <li>
          <span class="n num">4</span>
          <h3>打完评价</h3>
          <p class="muted">给场地打分，帮其他球友挑场。</p>
        </li>
      </ol>
    </section>

    <!-- ============================== 球友说 + 公告 -->
    <section class="container block split">
      <div class="voices">
        <h2>球友说</h2>
        <ul>
          <li v-for="r in reviews" :key="r.id">
            <UserAvatar :name="r.nickname" :color="r.avatarColor" :size="36" />
            <div>
              <p class="quote">{{ r.content }}</p>
              <p class="faint small">{{ r.nickname }} 在 {{ r.courtName }} · {{ timeAgo(r.createdAt) }}</p>
            </div>
          </li>
        </ul>
      </div>
      <div class="notices">
        <div class="block-head">
          <h2>公告</h2>
          <router-link to="/notices" class="more">全部公告</router-link>
        </div>
        <ul>
          <li v-for="n in notices.slice(0, 4)" :key="n.id">
            <router-link :to="{ path: '/notices', hash: '#n' + n.id }">
              <span v-if="n.pinned" class="pin">置顶</span>
              <span class="t">{{ n.title }}</span>
              <span class="faint small">{{ dayjs(n.createdAt).format('M月D日') }}</span>
            </router-link>
          </li>
        </ul>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, defineAsyncComponent } from 'vue'
import { useRouter } from 'vue-router'
import gsap from 'gsap'
import { publicApi } from '@/api'
import { useRulesStore } from '@/stores/rules'
import { dayjs, money, timeAgo, COURT_TYPE } from '@/utils/format'
import UserAvatar from '@/components/UserAvatar.vue'
import CourtMini from '@/components/CourtMini.vue'

const Court3D = defineAsyncComponent(() => import('@/components/Court3D.vue'))

const router = useRouter()
const rules = useRulesStore()
const today = dayjs().format('YYYY-MM-DD')

const stats = ref({})
const courts = ref([])
const reviews = ref([])
const notices = ref([])
const schedule = ref(null)
const titleEl = ref()
const swooshEl = ref()
const counters = ref({ hours: 0, bookings: 0, users: 0, rating: 0 })

const homeLoaded=ref(false)
const tonight = computed(() => {
  if (!schedule.value) return []
  return schedule.value.rows
    .filter((r) => r.court.status === 'OPEN')
    .map((r) => ({ court: r.court, free: r.cells.filter((c) => c.state === 'FREE' && c.hour >= Math.max(18, dayjs().hour() + 1)).map((c) => c.hour) }))
})

const statItems = computed(() => [
  { label: '累计预约小时', value: stats.value.hours, display: Math.round(counters.value.hours).toLocaleString() },
  { label: '有效预约', value: stats.value.bookings, display: Math.round(counters.value.bookings).toLocaleString() },
  { label: '注册球友', value: stats.value.users, display: Math.round(counters.value.users) },
  { label: '场地平均评分', value: stats.value.rating, display: counters.value.rating.toFixed(1) }
])

onMounted(async () => {
  // 标题入场：唯一的编排动画
  if (titleEl.value && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    gsap.from(titleEl.value.querySelectorAll('.ln'), { yPercent: 110, opacity: 0, duration: 1, stagger: 0.12, ease: 'power4.out', delay: 0.1 })
    // 笔刷弧线：标题落定后一笔画出
    if (swooshEl.value) {
      gsap.fromTo(swooshEl.value, { strokeDashoffset: 1 }, { strokeDashoffset: 0, duration: 0.7, ease: 'power2.inOut', delay: 0.95 })
    }
  }

  const [s, c, r, n, sch] = await Promise.allSettled([
    publicApi.stats(),
    publicApi.courts(),
    publicApi.latestReviews(6),
    publicApi.notices(),
    publicApi.schedule(today)
  ])
  if (s.status === 'fulfilled') {
    stats.value = s.value
    gsap.to(counters.value, { hours: s.value.hours, bookings: s.value.bookings, users: s.value.users, rating: s.value.rating ?? 0, duration: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 1.6, ease: 'power2.out' })
  }
  if (c.status === 'fulfilled') courts.value = c.value
  if (r.status === 'fulfilled') reviews.value = r.value.slice(0, 4)
  if (n.status === 'fulfilled') notices.value = n.value
  if (sch.status === 'fulfilled') schedule.value = sch.value
  homeLoaded.value=true
})
</script>

<style scoped lang="scss">
@use '@/styles/tokens.scss' as *;

// ---------------------------------------------------------------- hero
.hero {
  position: relative;
  min-height: calc(100vh - var(--header-h));
  max-height: 940px;
  display: flex;
  align-items: flex-end;
  margin-top: calc(var(--header-h) * -1);
  padding-top: var(--header-h);
  overflow: hidden;
  @include md {
    min-height: auto;
    max-height: none;
    flex-direction: column;
    align-items: stretch;
  }
}

.court-stage {
  position: absolute;
  inset: 0;
  // 3D 场景铺满，底部与左侧渐隐给文字让位
  -webkit-mask-image: linear-gradient(to bottom, #000 55%, transparent 98%);
  mask-image: linear-gradient(to bottom, #000 55%, transparent 98%);
  @include md {
    position: relative;
    height: 56vh;
    min-height: 320px;
  }
}

.hero-inner {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: 1fr 340px;
  align-items: end;
  gap: 40px;
  padding-bottom: 56px;
  pointer-events: none;
  > * {
    pointer-events: auto;
  }
  @include md {
    grid-template-columns: 1fr;
    padding-bottom: 32px;
    margin-top: -60px;
  }
}

.hero-title {
  position: relative;
  font-size: var(--fs-4xl);
  line-height: 0.98;
  letter-spacing: -0.01em;
  color: var(--chalk-50);
  .ln {
    display: block;
    overflow: hidden;
    padding-bottom: 0.06em; // 描边不被 overflow 裁掉
  }
  .w {
    display: inline-block;
    filter: drop-shadow(0 6px 30px rgba(0, 0, 0, 0.55));
  }
  // 笔刷弧线：压在第二行字底
  .swoosh {
    position: absolute;
    left: 0.04em;
    bottom: -0.22em;
    width: 3.6em;
    height: auto;
    pointer-events: none;
    path {
      fill: none;
      stroke: var(--leather-hi);
      stroke-width: 7;
      stroke-linecap: round;
      stroke-dasharray: 1;
      opacity: 0.9;
    }
  }
}

.lede {
  margin-top: 22px;
  max-width: 34em;
  font-size: var(--fs-md);
  color: var(--chalk-100);
  text-shadow: 0 2px 16px rgba(0, 0, 0, 0.8);
}

.cta {
  display: flex;
  gap: 12px;
  margin-top: 28px;
  flex-wrap: wrap;
}

// 记分牌风格的“今晚空场”
.tonight {
  background: rgba(15, 12, 9, 0.88);
  border: 1px solid var(--wood-500);
  border-radius: var(--r-lg);
  padding: 18px 18px 14px;
  backdrop-filter: blur(10px);
  box-shadow: 0 20px 50px rgba(0, 0, 0, 0.45);

  .tonight-head {
    display: flex;
    justify-content: space-between;
    align-items: baseline;
    font-family: var(--font-title);
    font-size: 18px;
    color: var(--amber);
    padding-bottom: 10px;
    border-bottom: 1px dashed var(--wood-500);
    margin-bottom: 6px;
  }
  ul {
    list-style: none;
    margin: 0;
    padding: 0;
  }
  li a {
    display: grid;
    grid-template-columns: 4px 1fr auto;
    align-items: center;
    gap: 10px;
    padding: 8px 4px;
    border-radius: var(--r-sm);
    transition: background-color 0.15s;
    &:hover {
      background: var(--wood-800);
    }
  }
  .swatch {
    width: 4px;
    height: 18px;
    border-radius: 2px;
  }
  .name {
    font-size: 14px;
    color: var(--chalk-100);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .hours {
    font-size: 17px;
    font-weight: 700;
    color: var(--amber);
    letter-spacing: 0.02em;
  }
  .empty {
    padding: 16px 0;
    font-size: 14px;
  }
  .tonight-foot {
    font-size: 12px;
    margin-top: 8px;
  }
}

// ---------------------------------------------------------------- 数据条
.strip {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  border-top: var(--court-line);
  border-bottom: var(--line);
  margin-top: 8px;
  @include sm {
    grid-template-columns: repeat(2, 1fr);
  }
  .stat {
    display: flex;
    flex-direction: column;
    padding: 22px 0 22px;
    & + .stat {
      padding-left: 24px;
      border-left: var(--line);
    }
    @include sm {
      &:nth-child(3) {
        padding-left: 0;
        border-left: none;
      }
      &:nth-child(n + 3) {
        border-top: var(--line);
      }
    }
  }
  .v {
    font-size: 44px;
    font-weight: 800;
    line-height: 1;
    color: var(--chalk-50);
  }
  .k {
    margin-top: 6px;
    font-size: 13px;
    color: var(--chalk-300);
  }
}

// ---------------------------------------------------------------- 区块
.block {
  margin-top: 72px;
  h2 {
    font-size: var(--fs-xl);
  }
}

.block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 20px;
  .more {
    font-size: 14px;
    color: var(--chalk-300);
    &:hover {
      color: var(--leather-hi);
    }
  }
}

.courts {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 18px;
}

.court-card {
  display: flex;
  flex-direction: column;
  background: var(--wood-800);
  border: var(--line);
  border-radius: var(--r-lg);
  overflow: hidden;
  transition: border-color 0.2s, transform 0.25s var(--ease-out);
  &:hover {
    border-color: var(--accent);
    transform: translateY(-3px);
  }
  .cover {
    position: relative;
    aspect-ratio: 16 / 9;
    background: #2b1a0e;
    &.outdoor {
      background: #16301f;
    }
    .flag {
      position: absolute;
      top: 10px;
      left: 10px;
      font-size: 12px;
      background: var(--amber);
      color: var(--wood-900);
      padding: 2px 8px;
      border-radius: 4px;
      font-weight: 600;
    }
  }
  .info {
    padding: 14px 16px 16px;
  }
  .row1 {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    h3 {
      font-size: 18px;
    }
  }
  .rating {
    display: inline-flex;
    align-items: center;
    gap: 3px;
    color: var(--amber);
    font-size: 17px;
    font-weight: 700;
  }
  .small {
    font-size: 13px;
    margin-top: 4px;
  }
  .price {
    margin-top: 10px;
    font-size: 13px;
    .num {
      font-size: 22px;
      font-weight: 700;
      color: var(--chalk-50);
      margin-right: 2px;
    }
  }
}

// ---------------------------------------------------------------- 流程
.how .steps {
  list-style: none;
  padding: 0;
  margin: 24px 0 0;
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 0;
  border-top: var(--line);
  @include md {
    grid-template-columns: repeat(2, 1fr);
  }
  @include sm {
    grid-template-columns: 1fr;
  }
  li {
    padding: 22px 22px 8px 0;
    position: relative;
    & + li {
      padding-left: 22px;
      border-left: var(--line);
      @include md {
        &:nth-child(3) {
          padding-left: 0;
          border-left: none;
        }
      }
      @include sm {
        padding-left: 0;
        border-left: none;
        border-top: var(--line);
      }
    }
  }
  .n {
    font-size: 56px;
    font-weight: 800;
    line-height: 1;
    color: var(--leather);
  }
  h3 {
    font-size: 19px;
    margin: 10px 0 6px;
  }
  p {
    font-size: 14px;
    max-width: 28ch;
  }
}

// ---------------------------------------------------------------- 球友说 + 公告
.split {
  display: grid;
  grid-template-columns: 1.3fr 1fr;
  gap: 48px;
  @include md {
    grid-template-columns: 1fr;
  }
  ul {
    list-style: none;
    margin: 0;
    padding: 0;
  }
}

.voices {
  h2 {
    margin-bottom: 20px;
  }
  li {
    display: flex;
    gap: 14px;
    padding: 16px 0;
    border-top: var(--line);
  }
  .quote {
    font-size: 16px;
    color: var(--chalk-50);
  }
  .small {
    font-size: 13px;
    margin-top: 4px;
  }
}

.notices {
  li a {
    display: flex;
    align-items: baseline;
    gap: 10px;
    padding: 14px 0;
    border-top: var(--line);
    &:hover .t {
      color: var(--leather-hi);
    }
  }
  .pin {
    flex-shrink: 0;
    font-size: 12px;
    color: var(--leather-hi);
    border: 1px solid var(--leather-lo);
    border-radius: 4px;
    padding: 0 6px;
  }
  .t {
    flex: 1;
    color: var(--chalk-100);
    transition: color 0.15s;
  }
  .small {
    font-size: 13px;
    flex-shrink: 0;
  }
}
</style>
