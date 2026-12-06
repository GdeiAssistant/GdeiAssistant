<script setup>
import { computed, ref, onMounted, onUnmounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ChevronRight } from 'lucide-vue-next'
import { getCurrentUserProfile } from '@/api/user'
import { messageBadge } from '@/composables/useMessageUnread'
import {
  USER_FEATURES_CHANGED_EVENT,
  USER_FEATURES_STORAGE_KEY,
  createFooterItems,
  createNavItems,
  isSidebarItemActive,
  readFeatureVisibilityConfig
} from './navigation'

const emit = defineEmits(['navigate'])
const router = useRouter()
const route = useRoute()
const { t } = useI18n()

const profile = ref(null)
const featureConfig = ref(readFeatureVisibilityConfig())

function syncFeatureConfig() {
  featureConfig.value = readFeatureVisibilityConfig()
}

function handleStorage(event) {
  if (!event || event.key === null || event.key === USER_FEATURES_STORAGE_KEY) {
    syncFeatureConfig()
  }
}

onMounted(async () => {
  syncFeatureConfig()
  window.addEventListener(USER_FEATURES_CHANGED_EVENT, syncFeatureConfig)
  window.addEventListener('storage', handleStorage)
  try {
    const res = await getCurrentUserProfile({ skipErrorTip: true })
    profile.value = res?.data || null
  } catch (_) {}
})

onUnmounted(() => {
  window.removeEventListener(USER_FEATURES_CHANGED_EVENT, syncFeatureConfig)
  window.removeEventListener('storage', handleStorage)
})

const navItems = computed(() => createNavItems(t, featureConfig.value))
const footerItems = computed(() => createFooterItems(t))

function isActive(path) {
  return isSidebarItemActive(route, path)
}

function navigate(path) {
  router.push(path)
  emit('navigate')
}

function avatarInitial() {
  const name = profile.value?.nickname || profile.value?.username || t('sidebar.notLoggedIn')
  return name.charAt(0)
}
</script>

<template>
  <aside class="campus-sidebar" :aria-label="t('navigationAccessibility.sidebarNavigation')">
    <div class="campus-sidebar__brand">
      <img class="campus-sidebar__mark" src="/favicon.svg" alt="" aria-hidden="true" width="30" height="30" />
      <span class="campus-sidebar__brand-name editorial-serif">{{ $t('about.appName') }}</span>
    </div>

    <nav class="campus-sidebar__nav" :aria-label="t('navigationAccessibility.primaryNavigation')">
      <ul class="campus-sidebar__list">
        <li
          v-for="item in navItems"
          :key="item.path"
          :class="{ 'campus-sidebar__nav-item--desktop-only': item.desktopOnly }"
        >
          <button
            class="campus-sidebar__item"
            :class="{ 'campus-sidebar__item--active': isActive(item.path) }"
            :aria-current="isActive(item.path) ? 'page' : undefined"
            @click="navigate(item.path)"
          >
            <component :is="item.icon" class="campus-sidebar__icon" />
            <span class="campus-sidebar__label">{{ item.label }}</span>
            <span v-if="item.showBadge && messageBadge" class="campus-sidebar__badge">{{ messageBadge }}</span>
          </button>
        </li>
      </ul>
    </nav>

    <div class="campus-sidebar__footer">
      <ul class="campus-sidebar__list">
        <li v-for="item in footerItems" :key="item.path">
          <button
            class="campus-sidebar__item"
            :class="{ 'campus-sidebar__item--active': isActive(item.path) }"
            @click="navigate(item.path)"
          >
            <component :is="item.icon" class="campus-sidebar__icon" />
            <span class="campus-sidebar__label">{{ item.label }}</span>
          </button>
        </li>
      </ul>

      <button class="campus-sidebar__profile" type="button" @click="navigate('/profile')">
        <div class="campus-sidebar__avatar">{{ avatarInitial() }}</div>
        <div class="campus-sidebar__profile-text">
          <p>{{ profile?.nickname || profile?.username || $t('sidebar.notLoggedIn') }}</p>
        </div>
        <ChevronRight class="campus-sidebar__chevron" />
      </button>
    </div>
  </aside>
</template>

<style scoped>
.campus-sidebar {
  position: fixed;
  top: 0;
  bottom: 0;
  left: 0;
  z-index: 48;
  display: flex;
  width: var(--rail-width, 232px);
  flex-direction: column;
  border-right: 1px solid var(--c-border);
  background: color-mix(in srgb, var(--c-surface) 45%, var(--c-bg));
}

.campus-sidebar__brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 64px;
  padding: 0 20px;
  border-bottom: 1px solid var(--c-divider);
}

.campus-sidebar__mark {
  width: 30px;
  height: 30px;
  flex: none;
  border-radius: 8px;
}

.campus-sidebar__brand-name {
  min-width: 0;
  overflow: hidden;
  color: var(--c-text-1);
  font-size: 16px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.campus-sidebar__badge {
  margin-left: auto;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--c-danger);
  color: #ffffff;
  font-size: 11px;
  font-weight: 700;
  line-height: 20px;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

.campus-sidebar__nav {
  flex: 1;
  overflow-y: auto;
  padding: 16px 12px;
}

.campus-sidebar__list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.campus-sidebar__item {
  position: relative;
  display: flex;
  width: 100%;
  min-height: 44px;
  align-items: center;
  gap: 12px;
  border: 0;
  border-radius: var(--radius-control);
  background: transparent;
  color: var(--c-text-2);
  cursor: pointer;
  font: inherit;
  font-size: var(--ds-font-callout);
  font-weight: 500;
  padding: 0 12px;
  text-align: left;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.campus-sidebar__item:hover {
  color: var(--c-text-1);
  background: var(--c-surface-hover);
}

.campus-sidebar__item--active,
.campus-sidebar__item--active:hover {
  color: var(--c-primary);
  background: var(--c-primary-soft);
  font-weight: 600;
}

.campus-sidebar__item--active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 9px;
  bottom: 9px;
  width: 2.5px;
  border-radius: 2px;
  background: var(--c-primary);
}

.campus-sidebar__icon {
  width: 18px;
  height: 18px;
  flex: none;
  stroke-width: 1.75;
}

.campus-sidebar__label {
  flex: 1;
  min-width: 0;
}

.campus-sidebar__footer {
  padding: 12px;
  border-top: 1px solid var(--c-divider);
}

.campus-sidebar__profile {
  display: flex;
  width: 100%;
  min-height: 48px;
  align-items: center;
  gap: 10px;
  margin-top: 8px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-surface);
  color: inherit;
  cursor: pointer;
  font: inherit;
  padding: 8px 10px;
  text-align: left;
  transition: border-color 0.15s ease;
}

.campus-sidebar__profile:hover {
  border-color: color-mix(in srgb, var(--c-primary) 45%, var(--c-border));
}

.campus-sidebar__avatar {
  display: grid;
  width: 30px;
  height: 30px;
  flex: none;
  place-items: center;
  border-radius: 999px;
  background: var(--c-primary-soft);
  color: var(--c-primary);
  font-size: 13px;
  font-weight: 650;
}

.campus-sidebar__profile-text {
  min-width: 0;
  flex: 1;
}

.campus-sidebar__profile-text p {
  overflow: hidden;
  margin: 0;
  color: var(--c-text-1);
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.campus-sidebar__chevron {
  width: 16px;
  height: 16px;
  flex: none;
  color: var(--c-text-3);
}

@media (max-width: 1023px) {
  .campus-sidebar {
    width: min(280px, 84vw);
    background: var(--c-surface);
    box-shadow: var(--shadow-lg);
    transform: translateX(-100%);
    visibility: hidden;
    transition: transform 0.22s ease, visibility 0s linear 0.22s;
  }

  .campus-sidebar--open {
    transform: translateX(0);
    visibility: visible;
    transition: transform 0.22s ease, visibility 0s;
  }
}
@media (max-width: 1023px) {
  .campus-sidebar__nav-item--desktop-only {
    display: none;
  }
}
</style>
