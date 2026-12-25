<script setup>
defineProps({
  avatar: { type: String, required: true },
  nickname: { type: String, default: '' },
  introduction: { type: String, default: '' }
})
</script>

<template>
  <section class="community-owner">
    <img :src="avatar" alt="" />
    <div>
      <p class="community-owner__name">{{ nickname }}</p>
      <p class="community-owner__intro">{{ introduction }}</p>
    </div>
  </section>
</template>

<style scoped>
.community-owner { display: flex; align-items: center; gap: 16px; padding: 18px 16px 8px; }
.community-owner img { width: 60px; height: 60px; flex: none; border-radius: 50%; object-fit: cover; }
.community-owner p { margin: 0; }
.community-owner__name { color: var(--c-text-1); font-size: 19px; font-weight: 600; line-height: 1.4; }
.community-owner__intro { color: var(--c-text-2); font-size: 14px; line-height: 1.6; }
</style>
