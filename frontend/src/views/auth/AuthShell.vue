<template>
  <div class="auth">
    <section class="art" aria-hidden="true">
      <svg class="court-lines" viewBox="0 0 600 900" preserveAspectRatio="xMidYMid slice">
        <!-- 俯视半场：底线在下 -->
        <g fill="none" stroke="rgba(247,243,236,.5)" stroke-width="3">
          <rect x="40" y="60" width="520" height="800" />
          <path d="M40 60h520" />
          <circle cx="300" cy="60" r="110" />
          <rect x="195" y="610" width="210" height="250" />
          <circle cx="300" cy="610" r="105" />
          <path d="M70 860V700a230 230 0 0 1 460 0v160" />
          <path d="M255 790a45 45 0 0 1 90 0" />
          <path d="M270 815h60" stroke-width="5" />
        </g>
        <circle class="ring" cx="300" cy="800" r="16" fill="none" stroke="var(--leather)" stroke-width="5" />
      </svg>
      <div class="art-copy">
        <AppLogo />
        <p class="line">今晚 19:00 的 1 号场，还空着。</p>
      </div>
    </section>

    <section class="form-side">
      <div class="box">
        <h1>{{ title }}</h1>
        <p class="muted sub">{{ subtitle }}</p>
        <slot />
      </div>
    </section>
  </div>
</template>

<script setup>
import AppLogo from '@/components/AppLogo.vue'

defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' }
})
</script>

<style scoped lang="scss">
@use '@/styles/tokens.scss' as *;

.auth {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.1fr 1fr;
  @include md {
    grid-template-columns: 1fr;
  }
}

.art {
  position: relative;
  overflow: hidden;
  // 木地板
  background:
    repeating-linear-gradient(90deg, rgba(0, 0, 0, 0.12) 0 1px, transparent 1px 22px),
    linear-gradient(160deg, #b26a2c, #7a4216 60%, #4a2610);
  @include md {
    display: none;
  }
  .court-lines {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
  }
  .ring {
    animation: pulse 2.4s ease-in-out infinite;
    transform-origin: 300px 800px;
  }
  .art-copy {
    position: absolute;
    left: 48px;
    top: 40px;
    right: 48px;
    .line {
      margin-top: 28vh;
      font-family: var(--font-title);
      font-size: clamp(32px, 3.6vw, 52px);
      line-height: 1.2;
      color: var(--chalk-50);
      max-width: 11em;
      text-shadow: 0 2px 30px rgba(0, 0, 0, 0.35);
    }
  }
}

@keyframes pulse {
  0%, 100% {
    transform: scale(1);
    opacity: 1;
  }
  50% {
    transform: scale(1.35);
    opacity: 0.55;
  }
}

.form-side {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 24px;
}

.box {
  width: 100%;
  max-width: 380px;
  h1 {
    font-size: var(--fs-2xl);
  }
  .sub {
    margin: 8px 0 28px;
  }
}
</style>
