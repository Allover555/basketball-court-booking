<template>
  <div class="nf">
    <div class="score num" aria-hidden="true">
      <span>4</span><span class="ball">0</span><span>4</span>
    </div>
    <h1 class="art-block">这个球没投进</h1>
    <p class="muted">你访问的页面不存在，可能已被移除或地址输入有误。</p>
    <div class="actions">
      <el-button type="primary" size="large" @click="router.push('/')">回到首页</el-button>
      <el-button size="large" @click="router.push('/book')">去约场</el-button>
    </div>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
const router = useRouter()
</script>

<style scoped lang="scss">
.nf {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 24px;
  gap: 14px;
  .score {
    font-size: clamp(120px, 22vw, 220px);
    font-weight: 900;
    line-height: 0.9;
    color: var(--chalk-50);
    display: flex;
    .ball {
      color: var(--leather);
    }
  }
  h1 {
    font-size: 28px;
  }
  .actions {
    display: flex;
    gap: 12px;
    margin-top: 10px;
  }
}
</style>
