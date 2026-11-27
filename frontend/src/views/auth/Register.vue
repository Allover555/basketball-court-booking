<template>
  <AuthShell title="注册" subtitle="注册即送 100 分初始信用分，按时签到还会加分。">
    <el-form ref="formRef" :model="form" :rules="rules" size="large" label-position="top" @submit.prevent="submit">
      <el-form-item label="用户名" prop="username">
        <el-input v-model.trim="form.username" placeholder="4-20 位字母、数字或下划线" autocomplete="username" />
      </el-form-item>
      <el-form-item label="昵称" prop="nickname">
        <el-input v-model.trim="form.nickname" placeholder="球场上大家怎么叫你" maxlength="16" />
      </el-form-item>
      <el-form-item label="手机号（选填）" prop="phone">
        <el-input v-model.trim="form.phone" placeholder="用于场馆联系你" maxlength="11" autocomplete="tel" />
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input v-model="form.password" type="password" placeholder="6-32 位" show-password autocomplete="new-password" />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirm">
        <el-input v-model="form.confirm" type="password" placeholder="再输入一次密码" show-password autocomplete="new-password" />
      </el-form-item>
      <el-button type="primary" native-type="submit" class="full" :loading="loading">注册并登录</el-button>
    </el-form>
    <p class="switch muted">
      已有账号？<router-link :to="{ name: 'login', query: route.query }" class="text-leather">去登录</router-link>
    </p>
  </AuthShell>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AuthShell from './AuthShell.vue'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', nickname: '', phone: '', password: '', confirm: '' })

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]{4,20}$/, message: '用户名为 4-20 位字母、数字或下划线', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度为 6-32 位', trigger: 'blur' }
  ],
  confirm: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_, v, cb) => (v === form.password ? cb() : cb(new Error('两次输入的密码不一致'))),
      trigger: 'blur'
    }
  ]
}

async function submit() {
  await formRef.value.validate()
  loading.value = true
  try {
    const { confirm, ...payload } = form
    const user = await auth.register(payload)
    ElMessage.success(`注册成功，欢迎你，${user.nickname}`)
    const redirect = route.query.redirect
    router.replace(typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/book')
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
.switch {
  margin-top: 24px;
  font-size: 14px;
}
</style>
