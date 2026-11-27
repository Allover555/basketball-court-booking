<template>
  <div class="container notices-page">
    <header class="page-head notices-head">
      <div>
        <p class="eyebrow">HOOPS / NOTICE BOARD</p>
        <h1 data-art="NOTICE">场馆公告</h1>
        <p class="sub">开放时间、预约规则和球馆现场动态，都在这里更新。</p>
      </div>
      <div v-if="!loading && !error" class="notice-count" aria-label="公告数量">
        <span class="num">{{ notices.length }}</span>
        <small>条公告</small>
      </div>
    </header>

    <section v-if="loading && !notices.length" class="notice-list" aria-label="正在加载公告">
      <article v-for="i in 4" :key="i" class="notice-skeleton panel">
        <el-skeleton animated :rows="3" />
      </article>
    </section>

    <section v-else-if="error" class="state-panel panel" role="alert">
      <el-icon :size="30"><WarningFilled /></el-icon>
      <h2>公告没有加载出来</h2>
      <p>{{ error }}</p>
      <el-button type="primary" @click="loadNotices">重新加载</el-button>
    </section>

    <section v-else-if="!notices.length" class="state-panel panel">
      <el-icon :size="30"><Bell /></el-icon>
      <h2>暂时没有新的公告</h2>
      <p>开放时间和临时安排会在这里公布。</p>
    </section>

    <section v-else class="notice-layout">
      <div class="notice-list">
        <article
          v-for="(notice, index) in notices"
          :id="`n${notice.id}`"
          :key="notice.id"
          class="notice-item panel"
          :class="{ pinned: Number(notice.pinned) === 1 }"
          :aria-current="route.hash === `#n${notice.id}` ? 'location' : undefined"
        >
          <div class="notice-rail" aria-hidden="true">
            <span class="num">{{ String(index + 1).padStart(2, '0') }}</span>
            <i />
          </div>
          <div class="notice-content">
            <div class="notice-meta">
              <span v-if="Number(notice.pinned) === 1" class="pin"><el-icon><Promotion /></el-icon>置顶</span>
              <time :datetime="notice.createdAt">{{ formatDate(notice.createdAt) }}</time>
              <span class="faint">{{ timeAgo(notice.createdAt) }}</span>
            </div>
            <h2>{{ notice.title }}</h2>
            <p class="notice-body">{{ notice.content }}</p>
          </div>
        </article>
      </div>
      <aside class="notice-aside panel">
        <h2>本期公告</h2>
        <nav aria-label="公告目录">
          <router-link v-for="n in notices" :key="n.id" class="aside-link" :to="{ name: 'notices', hash: '#n' + n.id }">{{ n.title }}</router-link>
        </nav>
        <div class="aside-rule" />
        <router-link to="/book" class="aside-link">打开预约日历 <el-icon><ArrowRight /></el-icon></router-link>
      </aside>
    </section>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowRight, Bell, Promotion, WarningFilled } from '@element-plus/icons-vue'
import { publicApi } from '@/api'
import { dayjs, timeAgo } from '@/utils/format'

const route = useRoute()
const notices = ref([])
const loading = ref(true)
const error = ref('')

function formatDate(value) {
  return value ? dayjs(value).format('YYYY.MM.DD') : '—'
}
async function loadNotices() {
  loading.value = true
  error.value = ''
  try {
    notices.value = await publicApi.notices()
  } catch (e) {
    error.value = e.message || '公告未能加载，请重试。'
  } finally {
    loading.value = false
  }
}
watch([() => route.hash, loading], ([hash, busy]) => {
  if (!busy && /^#n\d+$/.test(hash)) document.getElementById(hash.slice(1))?.scrollIntoView({ block: 'start' })
}, { flush: 'post' })
onMounted(loadNotices)
</script>

<style scoped lang="scss">
@use '@/styles/tokens.scss' as *;

.notices-page {
  padding-block: clamp(26px, 5vw, 62px) 72px;
}

.notices-head {
  margin-bottom: 30px;
}

.eyebrow {
  margin-bottom: 8px;
  color: var(--leather-hi);
  font-family: var(--font-num);
  font-size: 12px;
  letter-spacing: 0.17em;
  font-weight: 700;
}

.notice-count {
  display: grid;
  justify-items: end;
  .num {
    color: var(--chalk-50);
    font-size: 45px;
    line-height: 0.92;
  }
  small { color: var(--chalk-300); font-size: 12px; }
  @include sm { display: none; }
}

.notice-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 260px;
  align-items: start;
  gap: 28px;
  @include md { grid-template-columns: 1fr; }
}

.notice-list {
  display: grid;
  gap: 12px;
}

.notice-item {
  position: relative;
  display: grid;
  grid-template-columns: 70px 1fr;
  gap: 19px;
  overflow: hidden;
  padding: 23px 24px 25px 0;
  scroll-margin-top: 85px;
  transition: border-color 0.25s, background-color 0.25s;
  &.pinned {
    border-color: color-mix(in srgb, var(--amber) 44%, var(--wood-600));
  }
  &[aria-current='location'] {
    border-color: var(--leather);
    background: color-mix(in srgb, var(--wood-800) 88%, var(--leather) 12%);
  }
  @include sm {
    grid-template-columns: 48px 1fr;
    gap: 13px;
    padding-right: 16px;
  }
}

.notice-rail {
  display: grid;
  justify-items: center;
  align-content: start;
  gap: 15px;
  min-height: 100%;
  color: var(--wood-400);
  .num { font-size: 26px; line-height: 1; }
  i {
    display: block;
    width: 2px;
    flex: 1;
    min-height: 68px;
    background: linear-gradient(var(--leather), transparent);
  }
}

.notice-content {
  min-width: 0;
  .notice-meta {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 10px;
    color: var(--chalk-300);
    font-size: 12px;
  }
  h2 {
    margin-top: 12px;
    color: var(--chalk-50);
    overflow-wrap: anywhere;
    font-size: 22px;
    line-height: 1.35;
  }
}

.pin {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 7px;
  border: 1px solid color-mix(in srgb, var(--amber) 55%, var(--wood-600));
  border-radius: var(--r-sm);
  color: var(--amber);
  font-size: 11px;
}

.notice-body {
  margin-top: 13px;
  color: var(--chalk-300);
  font-size: 15px;
  line-height: 1.9;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.notice-aside {
  position: sticky;
  top: 84px;
  padding: 22px;
  background: linear-gradient(155deg, color-mix(in srgb, var(--wood-800) 88%, var(--leather) 12%), var(--wood-800));
  nav { max-height: 40vh; overflow: auto; overflow-wrap: anywhere; }
  @include md { display: none; }
  h2 { margin-top: 4px; font-size: 24px; }
  .muted { margin-top: 12px; font-size: 13px; line-height: 1.8; }
}

.aside-rule {
  height: 1px;
  margin: 23px 0 16px;
  background: var(--wood-600);
}

.aside-link {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px dashed var(--wood-600);
  color: var(--chalk-100);
  font-size: 13px;
  &:last-child { border-bottom: 0; }
  &:hover { color: var(--leather-hi); }
}

.state-panel {
  display: grid;
  justify-items: center;
  gap: 9px;
  padding: 72px 24px;
  text-align: center;
  color: var(--chalk-300);
  h2 { color: var(--chalk-50); font-size: 23px; }
  p { max-width: 420px; font-size: 13px; }
}

.notice-skeleton {
  padding: 22px 24px;
}
</style>
