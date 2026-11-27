<template>
  <AuthShell title="登录" subtitle="登录后即可预约场地、查看签到码和信用分。">
    <el-form ref="formRef" :model="form" :rules="rules" size="large" label-position="top" @submit.prevent="submit">
      <el-form-item label="用户名" prop="username">
        <el-input v-model.trim="form.username" placeholder="请输入用户名" autocomplete="username" :prefix-icon="User" />
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password autocomplete="current-password" :prefix-icon="Lock" />
      </el-form-item>
      <el-button type="primary" native-type="submit" class="full" :loading="loading">登录</el-button>
    </el-form>

    <div class="demo">
      <span class="muted">演示账号</span>
      <button type="button" class="chip" @click="fill('demo', '123456')">球友 demo</button>
      <button type="button" class="chip" @click="fill('admin', 'admin123')">管理员 admin</button>
    </div>

    <p class="switch muted">
      还没有账号？<router-link :to="{ name: 'register', query: route.query }" class="text-leather">立即注册</router-link>
    </p>
  </AuthShell>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import AuthShell from './AuthShell.vue'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', password: '' })
const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

function fill(u, p) {
  form.username = u
  form.password = p
  submit()
}

async function submit() {
  await formRef.value.validate()
  loading.value = true
  try {
    const user = await auth.login(form)
    ElMessage.success(`欢迎回来，${user.nickname}`)
    const redirect = route.query.redirect
    // 管理员默认进后台，普通用户回到来源页
    if (typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//')) {
      if (redirect.startsWith('/admin') || redirect.startsWith('/screen') || redirect.startsWith('/kiosk')) {
        router.replace(user.role === 'ADMIN' ? redirect : '/')
      } else {
        router.replace(redirect)
      }
    } else {
      router.replace(user.role === 'ADMIN' ? '/admin' : '/')
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped lang="scss">
.full {
  width: 100%;
  margin-top: 8px;
}
.demo {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 22px;
  font-size: 13px;
}
.chip {
  border: var(--line-strong);
  background: transparent;
  color: var(--chalk-100);
  border-radius: var(--r-pill);
  padding: 5px 12px;
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.2s, color 0.2s;
  &:hover {
    border-color: var(--leather);
    color: var(--leather-hi);
  }
}
.switch {
  margin-top: 28px;
  font-size: 14px;
}
</style>
