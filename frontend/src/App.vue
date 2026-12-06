<script setup>
import { computed, defineAsyncComponent, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import AppToast from '@/components/ui/AppToast.vue'
import { refreshMessageUnread, resetMessageUnread } from '@/composables/useMessageUnread'
import { isCommunityPath, shouldUseDesktopShell } from '@/router'

const DESKTOP_SIDEBAR_MEDIA_QUERY = '(min-width: 1024px)'

const route = useRoute()
const AppSidebar = defineAsyncComponent(() => import('@/layout/AppSidebar.vue'))

const isCommunityRoute = computed(() => isCommunityPath(route.path))
const usesDesktopShell = computed(() => shouldUseDesktopShell(route))

const desktopMediaQuery =
  typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia(DESKTOP_SIDEBAR_MEDIA_QUERY)
    : null
const isDesktopViewport = ref(Boolean(desktopMediaQuery?.matches))
const showDesktopSidebar = computed(() => usesDesktopShell.value && isDesktopViewport.value)

let unreadTimer

function handleDesktopViewportChange(event) {
  isDesktopViewport.value = event.matches
}

function refreshVisibleUnread() {
  if (showDesktopSidebar.value && !document.hidden) {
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
  [showDesktopSidebar, () => route.path],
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
  <div :class="{ 'desktop-route-shell': usesDesktopShell }">
    <AppSidebar v-if="showDesktopSidebar" class="desktop-route-shell__sidebar" />
    <div :class="{ 'desktop-route-shell__content': usesDesktopShell }">
      <router-view v-slot="{ Component }">
        <transition :name="transitionName" mode="out-in">
          <component :is="Component" />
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
  --rail-width: 232px;
  min-height: 100vh;
  background-color: var(--c-bg);
}

@media (min-width: 1024px) {
  .desktop-route-shell {
    min-height: 100vh;
    padding-left: var(--rail-width);
    background-color: var(--c-bg);
    background-image: var(--paper-noise);
    background-repeat: repeat;
  }

  .desktop-route-shell__content {
    min-height: 100vh;
    min-width: 0;
  }
}

@media (max-width: 1023px) {
  .desktop-route-shell__sidebar {
    display: none;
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
