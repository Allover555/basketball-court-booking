<template>
  <router-view v-slot="{ Component, route }">
    <component :is="Component" :key="route.matched[0]?.path" />
  </router-view>
</template>

<script setup>
import { onMounted } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { useRulesStore } from '@/stores/rules'

const auth = useAuthStore()
const rules = useRulesStore()

onMounted(() => {
  rules.load()
  // 打开页面时同步一次余额、信用分；token 失效会被拦截器自动清除
  if (auth.token) auth.refresh().catch(() => {})
})
</script>
