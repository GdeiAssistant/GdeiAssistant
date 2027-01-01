<script setup>
import { computed, onMounted, onUnmounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { Home, Bell, UserRound } from 'lucide-vue-next'
import { goBackOr } from '@/router/goBack'
import PageBar from '@/components/ui/PageBar.vue'
import TranslationNotice from '@/components/ui/TranslationNotice.vue'
import AppHeader from './AppHeader.vue'
import { resolveRouteTitle } from './navigation'
import { messageBadge, refreshMessageUnread, resetMessageUnread } from '@/composables/useMessageUnread'

const router = useRouter()
const route = useRoute()
const { t } = useI18n()
let unreadTimer
const refreshVisibleUnread = () => { if (!document.hidden) refreshMessageUnread() }
watch(() => route.path, refreshVisibleUnread)

const isScenic = computed(() => route.meta?.scenic === true)
// Pages about one person or one notice carry their own heading.
const heading = computed(() => (isScenic.value || route.params.id ? '' : resolveRouteTitle(route, t)))
const showsPageBar = computed(() => Boolean(heading.value || route.meta.backTo))
const mobileTabs = computed(() => [
  { path: '/home', label: t('tab.home'), icon: Home },
  { path: '/info', label: t('tab.info'), icon: Bell },
  { path: '/profile', label: t('tab.profile'), icon: UserRound }
])

function isMobileTabActive(path) {
  return route.path === path || route.path.startsWith(path + '/')
}

onMounted(() => {
  refreshVisibleUnread()
  unreadTimer = setInterval(refreshVisibleUnread, 30000)
  window.addEventListener('social-auth-changed', resetMessageUnread)
  document.addEventListener('visibilitychange', refreshVisibleUnread)
})

onUnmounted(() => {
  clearInterval(unreadTimer)
  window.removeEventListener('social-auth-changed', resetMessageUnread)
  document.removeEventListener('visibilitychange', refreshVisibleUnread)
})
</script>

<template>
  <div class="campus-app-shell" :class="{ 'page-sky': !isScenic }">
    <AppHeader :overlay="isScenic" />

    <main class="campus-content" :class="{ 'campus-content--scenic': isScenic }">
      <PageBar
        v-if="showsPageBar"
        :title="heading"
        :landmark="heading ? route.meta.landmark : ''"
        :back="Boolean(route.meta.backTo)"
        @back="goBackOr(router, route.meta.backTo)"
      />
      <TranslationNotice v-else-if="!isScenic" />
      <router-view />
    </main>

    <nav class="campus-mobile-tabbar" :aria-label="t('navigationAccessibility.mainNavigation')">
      <button
        v-for="tab in mobileTabs"
        :key="tab.path"
        type="button"
        class="campus-mobile-tabbar__item"
        :class="{ 'campus-mobile-tabbar__item--active': isMobileTabActive(tab.path) }"
        :aria-current="isMobileTabActive(tab.path) ? 'page' : undefined"
        @click="router.push(tab.path)"
      >
        <component :is="tab.icon" class="campus-mobile-tabbar__icon" />
        <span>{{ tab.label }}</span>
        <span v-if="tab.path === '/info' && messageBadge" class="message-unread-badge">{{ messageBadge }}</span>
      </button>
    </nav>
  </div>
</template>

<style scoped>
.campus-app-shell {
  position: relative;
  min-height: 100vh;
  background-color: var(--c-bg);
}

.campus-content {
  width: 100%;
  max-width: 920px;
  margin: 0 auto;
  padding: 26px 40px 64px;
}

.campus-content :deep(.subpage-bar) {
  --inset: 0px;
  margin-bottom: 18px;
  padding-top: 0;
}

.campus-content--scenic {
  max-width: none;
  padding: 0 0 64px;
}

.campus-mobile-tabbar {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 50;
  display: none;
  grid-template-columns: repeat(3, 1fr);
  padding: 6px 8px calc(6px + env(safe-area-inset-bottom, 0px));
  background: var(--c-surface);
  box-shadow: 0 -1px 0 var(--c-divider);
}

.campus-mobile-tabbar__item {
  position: relative;
  display: flex;
  min-height: 52px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  border: 0;
  background: transparent;
  color: var(--c-text-2);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.campus-mobile-tabbar__icon {
  width: 23px;
  height: 23px;
  stroke-width: 1.7;
}

.campus-mobile-tabbar__item--active {
  color: var(--c-primary);
  font-weight: 600;
}

@media (max-width: 1023px) {
  .campus-mobile-tabbar { display: grid; }

  .campus-content {
    max-width: 48rem;
    padding: 6px 24px calc(92px + env(safe-area-inset-bottom, 0px));
  }

  .campus-content--scenic {
    max-width: none;
    padding: 0 0 calc(92px + env(safe-area-inset-bottom, 0px));
  }
}

@media (max-width: 767px) {
  .campus-content { padding-right: 16px; padding-left: 16px; }
  .campus-content--scenic { padding-right: 0; padding-left: 0; }
}
</style>
