<template>
  <span class="avatar" :style="{ width: size + 'px', height: size + 'px', background: color || '#6b5a47', fontSize: size * 0.42 + 'px' }">
    {{ initial(name) }}
  </span>
</template>

<script setup>
import { initial } from '@/utils/format'

defineProps({
  name: { type: String, default: '' },
  color: { type: String, default: '' },
  size: { type: Number, default: 32 }
})
</script>

<style scoped lang="scss">
.avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  color: #fff;
  font-family: var(--font-title);
  flex-shrink: 0;
  user-select: none;
  box-shadow: inset 0 -2px 0 rgba(0, 0, 0, 0.18);
}
</style>
