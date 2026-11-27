<template>
  <div class="shell">
    <header class="header" :class="{ scrolled }">
      <div class="container bar">
        <AppLogo />
        <nav class="nav" aria-label="主导航">
          <router-link v-for="n in nav" :key="n.to" :to="n.to" class="link" :class="{ on: isOn(n) }">{{ n.label }}</router-link>
        </nav>
        <div class="right">
          <template v-if="auth.isLogin">
            <router-link v-if="!auth.isAdmin" to="/my/scan" class="scan-btn" aria-label="扫码签到">
              <el-icon :size="18"><Camera /></el-icon>
              <span class="hide-sm">扫码签到</span>
            </router-link>
            <router-link v-if="auth.isAdmin" to="/admin" class="scan-btn">
              <el-icon :size="18"><DataBoard /></el-icon>
              <span class="hide-sm">管理后台</span>
            </router-link>
            <el-dropdown trigger="click" @command="onCommand">
              <button type="button" class="me" aria-label="账户菜单">
                <UserAvatar :name="auth.user?.nickname" :color="auth.user?.avatarColor" :size="32" />
                <span class="me-text hide-sm">
                  <span class="nick">{{ auth.user?.nickname }}</span>
                  <span class="bal num">¥{{ money(auth.user?.balance) }}</span>
                </span>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile" :icon="User">个人中心</el-dropdown-item>
                  <el-dropdown-item command="bookings" :icon="Tickets">我的预约</el-dropdown-item>
                  <el-dropdown-item v-if="auth.isAdmin" command="admin" :icon="DataBoard">管理后台</el-dropdown-item>
                  <el-dropdown-item command="logout" :icon="SwitchButton" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <router-link :to="{ name: 'login', query: { redirect: route.fullPath } }" class="link">登录</router-link>
            <el-button type="primary" @click="router.push('/register')">注册</el-button>
          </template>
          <button type="button" class="menu-btn" aria-label="打开菜单" @click="drawer = true">
            <el-icon :size="22"><Menu /></el-icon>
          </button>
        </div>
      </div>
    </header>

    <el-drawer v-model="drawer" direction="rtl" size="260px" :with-header="false" class="mobile-nav">
      <nav class="m-nav" aria-label="移动端导航">
        <router-link v-for="n in nav" :key="n.to" :to="n.to" class="m-link" @click="drawer = false">{{ n.label }}</router-link>
        <template v-if="auth.isLogin">
          <router-link to="/my/bookings" class="m-link" @click="drawer = false">我的预约</router-link>
          <router-link to="/my" class="m-link" @click="drawer = false">个人中心</router-link>
        </template>
      </nav>
    </el-drawer>

    <main class="main">
      <router-view v-slot="{ Component }">
        <transition name="page" mode="out-in">
          <component :is="Component" :key="route.path" />
        </transition>
      </router-view>
    </main>

    <footer class="footer">
      <div class="container foot">
        <AppLogo />
        <p class="faint">体育馆一层服务台 · 开放时间以各场地排期为准</p>
        <p class="faint">HOOPS / 场地预约与现场签到</p>
      </div>
    </footer>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { User, Tickets, DataBoard, SwitchButton } from '@element-plus/icons-vue'
import AppLogo from '@/components/AppLogo.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { useAuthStore } from '@/stores/auth'
import { money } from '@/utils/format'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const drawer = ref(false)
const scrolled = ref(false)

const nav = [
  { to: '/', label: '首页', exact: true },
  { to: '/book', label: '预约日历' },
  { to: '/courts', label: '场地' },
  { to: '/notices', label: '公告' }
]
const isOn = (n) => (n.exact ? route.path === n.to : route.path.startsWith(n.to))

function onScroll() {
  scrolled.value = window.scrollY > 8
}
onMounted(() => window.addEventListener('scroll', onScroll, { passive: true }))
onBeforeUnmount(() => window.removeEventListener('scroll', onScroll))

async function onCommand(cmd) {
  if (cmd === 'profile') router.push('/my')
  if (cmd === 'bookings') router.push('/my/bookings')
  if (cmd === 'admin') router.push('/admin')
  if (cmd === 'logout') {
    await ElMessageBox.confirm('确定退出登录吗？', '退出登录', { confirmButtonText: '退出', cancelButtonText: '取消' })
    auth.logout()
    router.push('/')
  }
}
</script>

<style scoped lang="scss">
@use '@/styles/tokens.scss' as *;

.shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.header {
  position: sticky;
  top: 0;
  z-index: 50;
  height: var(--header-h);
  transition: background-color 0.25s, border-color 0.25s;
  border-bottom: 1px solid transparent;
  &.scrolled {
    background: rgba(20, 16, 12, 0.86);
    backdrop-filter: blur(12px) saturate(140%);
    border-bottom-color: var(--wood-600);
  }
}

.bar {
  height: 100%;
  display: flex;
  align-items: center;
  gap: 32px;
}

.nav {
  display: flex;
  gap: 4px;
  @include md {
    display: none;
  }
}

.link {
  position: relative;
  padding: 8px 12px;
  color: var(--chalk-300);
  font-size: 15px;
  border-radius: var(--r-sm);
  transition: color 0.2s;
  &:hover {
    color: var(--chalk-50);
  }
  &.on {
    color: var(--chalk-50);
    &::after {
      content: '';
      position: absolute;
      left: 12px;
      right: 12px;
      bottom: 2px;
      height: 2px;
      background: var(--leather);
      border-radius: 2px;
    }
  }
}

.right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.scan-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 36px;
  padding: 0 14px;
  border-radius: var(--r-pill);
  border: var(--line-strong);
  color: var(--chalk-100);
  font-size: 14px;
  transition: border-color 0.2s, color 0.2s;
  &:hover {
    border-color: var(--leather);
    color: var(--leather-hi);
  }
  @include sm {
    padding: 0 10px;
  }
}

.me {
  display: flex;
  align-items: center;
  gap: 10px;
  background: none;
  border: none;
  padding: 4px;
  cursor: pointer;
  color: inherit;
  border-radius: var(--r-pill);
  .me-text {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    line-height: 1.2;
  }
  .nick {
    font-size: 14px;
    color: var(--chalk-50);
  }
  .bal {
    font-size: 14px;
    color: var(--amber);
  }
}

.menu-btn {
  display: none;
  background: none;
  border: none;
  color: var(--chalk-100);
  cursor: pointer;
  padding: 6px;
  @include md {
    display: inline-flex;
  }
}

.hide-sm {
  @include sm {
    display: none !important;
  }
}

.m-nav {
  display: flex;
  flex-direction: column;
  padding-top: 12px;
}
.m-link {
  padding: 14px 8px;
  font-size: 17px;
  border-bottom: var(--line);
  color: var(--chalk-100);
  &.router-link-exact-active {
    color: var(--leather-hi);
  }
}

.main {
  flex: 1;
}

.footer {
  border-top: var(--line);
  padding: 32px 0 40px;
  margin-top: 40px;
  .foot {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 12px 32px;
    font-size: 13px;
    p:last-child {
      margin-left: auto;
      @include md {
        margin-left: 0;
      }
    }
  }
}

// 页面切换
.page-enter-active,
.page-leave-active {
  transition: opacity 0.22s var(--ease-out), transform 0.22s var(--ease-out);
}
.page-enter-from {
  opacity: 0;
  transform: translateY(8px);
}
.page-leave-to {
  opacity: 0;
}
</style>
