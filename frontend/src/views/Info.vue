<template>
  <div class="space-y-5">
    <div class="message-categories">
      <RouterLink v-for="category in categories" :key="category.key" :to="category.path" class="message-category hover:border-[var(--c-border-hover)] transition-colors">
        <span class="message-category__icon"><component :is="category.icon" :size="20" aria-hidden="true" /></span>
        <span class="message-category__label">{{ category.label }}</span>
        <span v-if="messageUnread[category.key]" class="message-unread-badge tabular-num">{{ messageUnread[category.key] > 99 ? '99+' : messageUnread[category.key] }}</span>
        <span v-if="messageUnread.errors[category.key]" class="text-sm">{{ t('common.networkError') }}</span>
      </RouterLink>
    </div>
    <AppCard>
      <template #header><span class="text-base font-semibold text-[var(--c-text-1)]">{{ t('info.noticeTitle') }}</span><RouterLink to="/info/announcements" class="message-more">{{ t('info.expand') }}</RouterLink></template>
      <div v-if="noticeError" role="alert" class="p-4">{{ t('common.networkError') }}</div>
      <RouterLink v-for="notice in notices" :key="notice.id" :to="`/info/announcements/${notice.id}`" class="notice-summary hover:bg-[var(--c-surface-hover)] transition-colors">
        <div class="font-semibold text-[var(--c-text-1)]">{{ notice.title }}</div>
        <div class="text-xs mt-1 text-[var(--c-text-3)] tabular-num">{{ notice.publishTime }}</div>
        <p class="line-clamp-2 text-sm mt-2 text-[var(--c-text-2)]">{{ notice.content }}</p>
      </RouterLink>
    </AppCard>
    <RouterLink to="/news" class="message-category message-category--link"><span class="font-semibold">{{ t('info.newsEntryTitle') }}</span><ChevronRight :size="18" aria-hidden="true" /></RouterLink>
  </div>
</template>
<script setup>
import { computed, ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { ChevronRight, HeartHandshake, Megaphone, MessageCircle, Package } from 'lucide-vue-next'
import request from '@/utils/request'
import AppCard from '@/components/ui/AppCard.vue'
import { messageUnread, refreshMessageUnread } from '@/composables/useMessageUnread'
const { t } = useI18n()
const notices = ref([])
const noticeError = ref(false)
const categories = computed(() => [
  { key: 'direct', icon: MessageCircle, label: t('social.chatsTitle'), path: '/social/chats' },
  { key: 'announcement', icon: Megaphone, label: t('info.noticeTitle'), path: '/info/announcements' },
  { key: 'interaction', icon: HeartHandshake, label: t('info.interaction'), path: '/info/interactions' },
  { key: 'service', icon: Package, label: t('info.serviceTitle'), path: '/info/services' }
])
onMounted(async () => {
  refreshMessageUnread()
  try {
    const response = await request.get('/information/announcement/start/0/size/3')
    if (!response?.success) throw new Error()
    notices.value = response.data || []
  } catch (_) { noticeError.value = true }
})
</script>
<style scoped>
.message-categories { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px; }
.message-category { display: flex; align-items: center; gap: 12px; min-height: 72px; padding: 16px 20px; border-radius: var(--radius-card); background: var(--c-surface); color: var(--c-text-1); text-decoration: none; }
.message-category { position: relative; min-width: 0; }
.message-category__label { min-width: 0; font-weight: 600; line-height: 1.4; }
.message-category__icon { display: grid; width: 40px; height: 40px; flex: none; place-items: center; border-radius: var(--radius-control); background: var(--c-primary-soft); color: var(--c-primary-ink); }
.message-category--link { justify-content: space-between; }
.message-category--link svg { color: var(--c-text-3); }
.message-more { display: inline-flex; min-height: 44px; align-items: center; margin-block: -10px; color: var(--c-primary); font-size: 14px; }
.message-more:hover { text-decoration: underline; }
.notice-summary { display: block; padding: 16px; border-top: 1px solid var(--c-divider); color: var(--c-text-2); text-decoration: none; }
@media (max-width: 767px) {
  .message-categories { gap: 10px; }
  .message-category { gap: 8px; padding: 12px 10px; }
  .message-category__label { font-size: 14px; }
  .message-category > .message-unread-badge { position: absolute; top: 6px; left: 40px; }
}
</style>
