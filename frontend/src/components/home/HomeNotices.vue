<script setup>
import { RouterLink } from 'vue-router'
import { ChevronRight } from 'lucide-vue-next'

defineProps({
  notices: { type: Array, required: true }
})
</script>

<template>
  <section class="home-notices" aria-labelledby="home-notices-title">
    <h2 id="home-notices-title" class="home-notices__title">{{ $t('home.railNoticeTitle') }}</h2>
    <RouterLink
      v-for="notice in notices"
      :key="notice.id"
      :to="notice.id ? `/info/announcements/${notice.id}` : '/info'"
      class="home-notice"
    >
      <span class="home-notice__text">{{ notice.title }}</span>
      <ChevronRight :size="16" aria-hidden="true" />
    </RouterLink>
    <RouterLink to="/info/announcements" class="home-notices__more">{{ $t('home.todayMore') }}</RouterLink>
  </section>
</template>

<style scoped>
.home-notices { flex: none; width: 320px; margin-left: auto; }
.home-notices__title { margin: 0 0 4px; color: var(--c-text-1); font-size: 15px; font-weight: 600; }

.home-notice {
  display: flex;
  min-height: 44px;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid var(--c-divider);
  color: var(--c-text-1);
  font-size: 15px;
  font-weight: 400;
}

.home-notice:hover { color: var(--c-primary); }
.home-notice svg { flex: none; color: var(--c-text-3); }
.home-notice__text { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.home-notices__more { display: inline-flex; min-height: 44px; align-items: center; font-size: 14px; font-weight: 400; }

@media (max-width: 767px) {
  .home-notices { grid-column: 1 / -1; width: 100%; margin: 4px 0 0; }
}
</style>
