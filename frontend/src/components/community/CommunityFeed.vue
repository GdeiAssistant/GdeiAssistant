<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { createCommunityPullMessages } from '@/views/community/communityContent'

// The object returned by useScrollLoad(). The list scrolls with the page.
const props = defineProps({
  feed: { type: Object, required: true }
})

const { t } = useI18n()
const messages = computed(() => createCommunityPullMessages(t))
const {
  items, error, retry, loading, finished, refreshing, pullY,
  handleTouchStart, handleTouchMove, handleTouchEnd
} = props.feed
const page = { get scrollTop() { return window.scrollY || document.documentElement.scrollTop } }
</script>

<template>
  <div
    class="community-feed"
    @touchstart="handleTouchStart"
    @touchmove="handleTouchMove($event, page)"
    @touchend="handleTouchEnd"
  >
    <div class="community-feed__pull" :style="{ height: pullY + 'px' }">
      <span v-if="refreshing"><i class="community-feed__spinner"></i>{{ messages.refreshing }}</span>
      <span v-else-if="pullY > 50">{{ messages.releaseToRefresh }}</span>
      <span v-else-if="pullY > 0">{{ messages.pullToRefresh }}</span>
    </div>

    <slot :items="items" />

    <AppLoadFailed v-if="error && !loading && !refreshing" @retry="retry" />
    <slot v-else-if="!loading && !refreshing && items.length === 0" name="empty" />

    <p v-if="loading && !refreshing" class="community-feed__status" role="status"><i class="community-feed__spinner"></i>{{ messages.loading }}</p>
    <p v-else-if="finished && items.length > 0" class="community-feed__status">{{ messages.noMore }}</p>
  </div>
</template>

<style scoped>
.community-feed__spinner {
  width: 18px;
  height: 18px;
  border: 2px solid var(--c-border);
  border-top-color: var(--c-primary);
  border-radius: 50%;
  animation: community-feed-spin 0.8s linear infinite;
}

@keyframes community-feed-spin {
  to { transform: rotate(360deg); }
}

.community-feed__pull {
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  color: var(--c-text-2);
  font-size: 14px;
}

.community-feed__pull span,
.community-feed__status { display: flex; align-items: center; gap: 8px; }

.community-feed__status {
  justify-content: center;
  margin: 0;
  padding: 28px 16px;
  color: var(--c-text-2);
  font-size: 14px;
}

@media (max-width: 767px) {
  .community-feed { min-height: 46vh; }
}
</style>
