<template>
  <section class="ops-workspace" :aria-label="title">
    <header class="ops-head">
      <div class="ops-head-copy">
        <div class="ops-kicker"><span class="ops-lines" aria-hidden="true"></span> 场馆运营 <span aria-hidden="true">/</span> {{ section }}</div>
        <h2>{{ title }}</h2>
        <p>{{ description }}</p>
      </div>
      <div v-if="$slots.actions" class="ops-head-actions"><slot name="actions" /></div>
    </header>
    <slot />
  </section>
</template>

<script setup>
defineProps({
  section: { type: String, required: true },
  title: { type: String, required: true },
  description: { type: String, required: true }
})
</script>

<style src="./HoopsOpsLedger.css"></style>
