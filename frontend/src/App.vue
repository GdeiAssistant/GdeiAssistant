<script setup>
import { computed, defineAsyncComponent, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { MODULE_BANNERS } from '@/components/scenery/scenery.js'
import AppToast from '@/components/ui/AppToast.vue'
import { resetTranslationView, useMachineTranslation } from '@/composables/useMachineTranslation'
import { refreshMessageUnread, resetMessageUnread } from '@/composables/useMessageUnread'
import { isCommunityPath, shouldUseDesktopShell } from '@/router'

const DESKTOP_HEADER_MEDIA_QUERY = '(min-width: 1024px)'

const route = useRoute()
const { locale } = useI18n()
const { reloadKey } = useMachineTranslation()
// Synchronous, so that the requests of the next page already belong to its own view.
watch([() => route.path, locale], resetTranslationView, { flush: 'sync' })
const AppHeader = defineAsyncComponent(() => import('@/layout/AppHeader.vue'))

const isCommunityRoute = computed(() => isCommunityPath(route.path))
const isCommunityDetail = computed(() => isCommunityRoute.value && route.matched.length === 1)
// Community pages keep the tint of their module's banner.
const skyStyle = computed(() => {
  const tint = MODULE_BANNERS[route.path.split('/')[1]]?.tint
  return tint ? { '--sky-tint': tint } : undefined
})
const usesDesktopShell = computed(() => shouldUseDesktopShell(route))

const desktopMediaQuery =
  typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia(DESKTOP_HEADER_MEDIA_QUERY)
    : null
const isDesktopViewport = ref(Boolean(desktopMediaQuery?.matches))
const showDesktopHeader = computed(() => usesDesktopShell.value && isDesktopViewport.value)

let unreadTimer

function handleDesktopViewportChange(event) {
  isDesktopViewport.value = event.matches
}

function refreshVisibleUnread() {
  if (showDesktopHeader.value && !document.hidden) {
    refreshMessageUnread()
  }
}

function startDesktopUnreadSync() {
  refreshVisibleUnread()
  if (!unreadTimer) {
    unreadTimer = setInterval(refreshVisibleUnread, 30000)
  }
  window.addEventListener('social-auth-changed', resetMessageUnread)
  document.addEventListener('visibilitychange', refreshVisibleUnread)
}

function stopDesktopUnreadSync() {
  if (unreadTimer) {
    clearInterval(unreadTimer)
    unreadTimer = undefined
  }
  window.removeEventListener('social-auth-changed', resetMessageUnread)
  document.removeEventListener('visibilitychange', refreshVisibleUnread)
}

watch(
  [showDesktopHeader, () => route.path],
  ([active], [wasActive] = []) => {
    if (active) {
      if (!wasActive) {
        startDesktopUnreadSync()
      } else {
        refreshVisibleUnread()
      }
    } else if (wasActive) {
      stopDesktopUnreadSync()
    }
  },
  { immediate: true }
)

onMounted(() => {
  if (!desktopMediaQuery) return
  isDesktopViewport.value = desktopMediaQuery.matches
  if (typeof desktopMediaQuery.addEventListener === 'function') {
    desktopMediaQuery.addEventListener('change', handleDesktopViewportChange)
  } else if (typeof desktopMediaQuery.addListener === 'function') {
    desktopMediaQuery.addListener(handleDesktopViewportChange)
  }
})

onUnmounted(() => {
  stopDesktopUnreadSync()
  if (!desktopMediaQuery) return
  if (typeof desktopMediaQuery.removeEventListener === 'function') {
    desktopMediaQuery.removeEventListener('change', handleDesktopViewportChange)
  } else if (typeof desktopMediaQuery.removeListener === 'function') {
    desktopMediaQuery.removeListener(handleDesktopViewportChange)
  }
})

const transitionName = computed(() => {
  return isCommunityRoute.value ? 'community-fade' : ''
})
</script>

<template>
  <div :class="{ 'desktop-route-shell': usesDesktopShell, 'page-sky': isCommunityRoute }" :style="skyStyle">
    <AppHeader v-if="showDesktopHeader" />
    <div :class="{ 'desktop-route-shell__content': usesDesktopShell, 'desktop-route-shell__content--detail': isCommunityDetail }">
      <router-view v-slot="{ Component }">
        <transition :name="transitionName" mode="out-in">
          <component :is="Component" :key="reloadKey" />
        </transition>
      </router-view>
    </div>
  </div>
  <AppToast />
</template>

<style scoped>
.community-fade-enter-active {
  animation: community-page-in 0.25s ease;
}
.community-fade-leave-active {
  animation: community-page-out 0.15s ease;
}

.desktop-route-shell {
  min-height: 100vh;
  background-color: var(--c-bg);
}

.desktop-route-shell__content {
  min-width: 0;
}

@media (min-width: 768px) {
  .desktop-route-shell__content--detail {
    max-width: 800px;
    margin: 0 auto;
    padding: 0 0 64px;
  }
}

@keyframes community-page-in {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
@keyframes community-page-out {
  from { opacity: 1; }
  to { opacity: 0; }
}
</style>
