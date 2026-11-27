<template>
  <div class="admin" :class="{ collapsed }">
    <aside class="side" aria-label="管理后台导航">
      <div class="side-head">
        <AppLogo to="/admin" :tag="collapsed ? '' : '管理'" />
      </div>
      <nav class="menu">
        <router-link v-for="m in menu" :key="m.to" :to="m.to" class="item" :title="m.label">
          <el-icon :size="18"><component :is="m.icon" /></el-icon>
          <span class="label">{{ m.label }}</span>
          <span v-if="m.badge && badges[m.badge]" class="badge num">{{ badges[m.badge] }}</span>
        </router-link>
        <div class="sep" />
        <a href="/screen" target="_blank" class="item" title="数据大屏">
          <el-icon :size="18"><Monitor /></el-icon>
          <span class="label">数据大屏</span>
          <el-icon class="ext" :size="12"><TopRight /></el-icon>
        </a>
        <a href="/kiosk" target="_blank" class="item" title="场地签到屏">
          <el-icon :size="18"><Iphone /></el-icon>
          <span class="label">场地签到屏</span>
          <el-icon class="ext" :size="12"><TopRight /></el-icon>
        </a>
        <router-link to="/" class="item" title="返回前台">
          <el-icon :size="18"><HomeFilled /></el-icon>
          <span class="label">返回前台</span>
        </router-link>
      </nav>
      <button type="button" class="collapse" :aria-label="collapsed ? '展开侧栏' : '收起侧栏'" @click="collapsed = !collapsed">
        <el-icon :size="16"><component :is="collapsed ? 'Expand' : 'Fold'" /></el-icon>
      </button>
    </aside>

    <div class="body">
      <header class="top">
        <button type="button" class="m-menu" aria-label="打开菜单" @click="mobile = true">
          <el-icon :size="20"><Menu /></el-icon>
        </button>
        <h1 class="title">{{ route.meta.title }}</h1>
        <div class="clock num" aria-label="当前时间">{{ now }}</div>
        <el-dropdown trigger="click" @command="onCommand">
          <button type="button" class="me">
            <UserAvatar :name="auth.user?.nickname" :color="auth.user?.avatarColor" :size="30" />
            <span class="nick">{{ auth.user?.nickname }}</span>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="home">返回前台</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </header>
      <main class="content">
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" :key="route.path" />
          </transition>
        </router-view>
      </main>
    </div>

    <el-drawer v-model="mobile" direction="ltr" size="240px" :with-header="false">
      <nav class="menu m">
        <router-link v-for="m in menu" :key="m.to" :to="m.to" class="item" @click="mobile = false">
          <el-icon :size="18"><component :is="m.icon" /></el-icon>
          <span class="label">{{ m.label }}</span>
        </router-link>
      </nav>
    </el-drawer>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppLogo from '@/components/AppLogo.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { useAuthStore } from '@/stores/auth'
import { adminApi } from '@/api'
import { dayjs } from '@/utils/format'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const collapsed = ref(localStorage.getItem('hoops_side') === '1')
const mobile = ref(false)
watch(collapsed, (v) => localStorage.setItem('hoops_side', v ? '1' : '0'))

const menu = [
  { to: '/admin/dashboard', label: '运营概览', icon: 'DataAnalysis' },
  { to: '/admin/schedule', label: '场地排期', icon: 'Calendar' },
  { to: '/admin/bookings', label: '预约订单', icon: 'Tickets' },
  { to: '/admin/checkin', label: '前台签到', icon: 'Finished', badge: 'checkin' },
  { to: '/admin/courts', label: '场地管理', icon: 'OfficeBuilding' },
  { to: '/admin/users', label: '用户与信用', icon: 'User' },
  { to: '/admin/notices', label: '公告管理', icon: 'Bell' },
  { to: '/admin/reviews', label: '评价管理', icon: 'ChatLineSquare' }
]

// 侧栏角标：当前可签到的场次数
const badges = reactive({ checkin: 0 })
async function loadBadges() {
  try {
    const r = await adminApi.bookings({ date: dayjs().format('YYYY-MM-DD'), status: 'BOOKED', size: 100 })
    badges.checkin = r.records.filter((b) => b.checkinOpen).length
  } catch {
    /* 忽略 */
  }
}

const now = ref('')
let timer
function tick() {
  now.value = dayjs().format('MM-DD HH:mm:ss')
}

onMounted(() => {
  tick()
  timer = setInterval(tick, 1000)
  loadBadges()
})
onBeforeUnmount(() => clearInterval(timer))
watch(() => route.path, loadBadges)

function onCommand(cmd) {
  if (cmd === 'home') router.push('/')
  if (cmd === 'logout') {
    auth.logout()
    router.push('/login')
  }
}
</script>

<style scoped lang="scss">
@use '@/styles/tokens.scss' as *;

.admin {
  --side-w: 220px;
  display: grid;
  grid-template-columns: var(--side-w) 1fr;
  min-height: 100vh;
  transition: grid-template-columns 0.25s var(--ease-out);
  &.collapsed {
    --side-w: 72px;
    .label,
    .badge,
    .ext {
      display: none;
    }
    .item {
      justify-content: center;
      padding: 0;
    }
  }
  @include md {
    grid-template-columns: 1fr;
  }
}

.side {
  position: sticky;
  top: 0;
  height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--wood-900);
  border-right: var(--line);
  padding: 16px 12px;
  @include md {
    display: none;
  }
}

.side-head {
  height: 44px;
  display: flex;
  align-items: center;
  padding: 0 8px;
  margin-bottom: 18px;
  overflow: hidden;
}

.menu {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
  &.m {
    padding-top: 8px;
  }
}

.item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  height: 42px;
  padding: 0 12px;
  border-radius: var(--r-md);
  color: var(--chalk-300);
  font-size: 14px;
  transition: background-color 0.15s, color 0.15s;
  &:hover {
    background: var(--wood-800);
    color: var(--chalk-50);
  }
  &.router-link-active {
    background: var(--wood-800);
    color: var(--chalk-50);
    &::before {
      content: '';
      position: absolute;
      left: -12px;
      top: 10px;
      bottom: 10px;
      width: 3px;
      border-radius: 0 3px 3px 0;
      background: var(--leather);
    }
    .el-icon {
      color: var(--leather-hi);
    }
  }
  .badge {
    margin-left: auto;
    min-width: 22px;
    height: 20px;
    padding: 0 6px;
    border-radius: 10px;
    background: var(--amber);
    color: var(--wood-900);
    font-size: 13px;
    font-weight: 700;
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }
  .ext {
    margin-left: auto;
    opacity: 0.5;
  }
}

.sep {
  height: 1px;
  background: var(--wood-700);
  margin: 10px 4px;
}

.collapse {
  align-self: flex-end;
  background: none;
  border: var(--line);
  border-radius: var(--r-sm);
  color: var(--chalk-300);
  width: 32px;
  height: 32px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  &:hover {
    color: var(--chalk-50);
    border-color: var(--wood-500);
  }
}

.body {
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.top {
  position: sticky;
  top: 0;
  z-index: 20;
  height: 60px;
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 0 28px;
  background: rgba(20, 16, 12, 0.9);
  backdrop-filter: blur(10px);
  border-bottom: var(--line);
  @include sm {
    padding: 0 16px;
  }
  .title {
    font-size: 20px;
  }
  .clock {
    margin-left: auto;
    font-size: 18px;
    color: var(--chalk-300);
    @include sm {
      display: none;
    }
  }
  .me {
    display: flex;
    align-items: center;
    gap: 8px;
    background: none;
    border: none;
    color: var(--chalk-100);
    cursor: pointer;
    padding: 4px;
    @include sm {
      margin-left: auto;
      .nick {
        display: none;
      }
    }
  }
}

.m-menu {
  display: none;
  background: none;
  border: none;
  color: var(--chalk-100);
  cursor: pointer;
  @include md {
    display: inline-flex;
  }
}

.content {
  padding: 28px;
  min-width: 0;
  @include sm {
    padding: 16px;
  }
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.18s;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
