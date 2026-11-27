<template>
  <router-link :to="to" class="logo" aria-label="HOOPS 首页">
    <svg class="ball" viewBox="0 0 64 64" aria-hidden="true">
      <circle cx="32" cy="32" r="29" fill="var(--leather)" />
      <g fill="none" stroke="#14100c" stroke-width="3.2" stroke-linecap="round">
        <path d="M3 32h58" />
        <path d="M32 3v58" />
        <path d="M12 11c9 8 9 34 0 42" />
        <path d="M52 11c-9 8-9 34 0 42" />
      </g>
    </svg>
    <span class="word">HOOPS</span>
    <span v-if="tag" class="tag">{{ tag }}</span>
  </router-link>
</template>

<script setup>
defineProps({
  to: { type: [String, Object], default: '/' },
  tag: { type: String, default: '' }
})
</script>

<style scoped lang="scss">
.logo {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: var(--chalk-50);
  user-select: none;

  .ball {
    width: 30px;
    height: 30px;
    transition: transform 0.6s var(--ease-out);
  }
  &:hover .ball {
    transform: rotate(180deg);
  }
  .word {
    font-family: var(--font-num);
    font-weight: 800;
    font-size: 26px;
    letter-spacing: 0.06em;
    line-height: 1;
  }
  .tag {
    font-size: 12px;
    color: var(--chalk-300);
    border: var(--line-strong);
    border-radius: 6px;
    padding: 2px 7px;
    margin-left: 2px;
  }
}
</style>
