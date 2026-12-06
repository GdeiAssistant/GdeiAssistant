<script setup>
import AppMotif from './AppMotif.vue'
</script>

<template>
  <div class="login-skyline" aria-hidden="true">
    <AppMotif name="skyline" class="login-skyline__motif" />
  </div>
</template>

<style scoped>
.login-skyline {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
  user-select: none;
  color: #9DB8A6;
  --kapok: #E2A493;
}

[data-theme="dark"] .login-skyline {
  color: #3E5A4A;
  --kapok: #7A4436;
}

.login-skyline__motif {
  position: absolute;
  left: 50%;
  bottom: -10px;
  width: min(116%, 960px);
  min-width: 420px;
  transform: translateX(-50%);
}
</style>
