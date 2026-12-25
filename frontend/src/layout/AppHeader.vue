<script setup>
import { computed, defineAsyncComponent, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import {
  DropdownMenuContent, DropdownMenuItem, DropdownMenuPortal, DropdownMenuRoot, DropdownMenuTrigger
} from 'reka-ui'
import { Bell, Info, Moon, Search, Settings, Sun, UserRound } from 'lucide-vue-next'
import { getCurrentUserProfile } from '@/api/user'
import { messageBadge } from '@/composables/useMessageUnread'
import { useThemeMode } from '@/composables/useThemeMode'
import { setThemeMode } from '@/theme'
import { supportsFeature } from '@/services/schoolAccess'
import {
  USER_FEATURES_CHANGED_EVENT, USER_FEATURES_STORAGE_KEY,
  createNavItems, isNavItemActive, readFeatureVisibilityConfig
} from './navigation'

const CommandPalette = defineAsyncComponent(() => import('@/components/ui/CommandPalette.vue'))

defineProps({
  /** Transparent header drawn over a page's own scenery */
  overlay: { type: Boolean, default: false }
})

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const isDark = useThemeMode()

const profile = ref(null)
const showPalette = ref(false)
const featureConfig = ref(readFeatureVisibilityConfig())
// The bell and the account menu carry messages and profile, so the text links stay short.
const navItems = computed(() => createNavItems(t, featureConfig.value, supportsFeature)
  .filter((item) => item.path !== '/info' && item.path !== '/profile'))
const accountName = computed(() => profile.value?.nickname || profile.value?.username || '')
const accountItems = computed(() => [
  { path: '/profile', label: t('tab.profile'), icon: UserRound },
  { path: '/settings', label: t('navigation.settings'), icon: Settings },
  { path: '/about', label: t('navigation.about'), icon: Info }
])

function syncFeatureConfig() {
  featureConfig.value = readFeatureVisibilityConfig()
}

function handleStorage(event) {
  if (!event || event.key === null || event.key === USER_FEATURES_STORAGE_KEY) syncFeatureConfig()
}

function handleShortcut(event) {
  if ((event.metaKey || event.ctrlKey) && event.key === 'k') {
    event.preventDefault()
    showPalette.value = true
  }
}

function toggleTheme() {
  setThemeMode(isDark.value ? 'light' : 'dark')
}

const isActive = (path) => isNavItemActive(route, path)

onMounted(async () => {
  window.addEventListener(USER_FEATURES_CHANGED_EVENT, syncFeatureConfig)
  window.addEventListener('storage', handleStorage)
  window.addEventListener('keydown', handleShortcut)
  try {
    const res = await getCurrentUserProfile({ skipErrorTip: true })
    profile.value = res?.data || null
  } catch (_) {
    // The menu still works without a name.
  }
})

onUnmounted(() => {
  window.removeEventListener(USER_FEATURES_CHANGED_EVENT, syncFeatureConfig)
  window.removeEventListener('storage', handleStorage)
  window.removeEventListener('keydown', handleShortcut)
})
</script>

<template>
  <header class="campus-header" :class="{ 'campus-header--overlay': overlay, 'campus-header--own-bar': route.meta.ownBar }">
    <div class="campus-header__inner">
      <button type="button" class="campus-header__brand" @click="router.push('/home')">
        <img src="/favicon.svg" alt="" width="30" height="30" />
        <span class="display-serif">{{ t('about.appName') }}</span>
      </button>

      <nav class="campus-header__nav" :aria-label="t('navigationAccessibility.primaryNavigation')">
        <button
          v-for="item in navItems"
          :key="item.path"
          type="button"
          class="campus-header__link"
          :class="{ 'campus-header__link--active': isActive(item.path) }"
          :aria-current="isActive(item.path) ? 'page' : undefined"
          @click="router.push(item.path)"
        >
          {{ item.label }}
        </button>
      </nav>

      <div class="campus-header__actions">
        <button type="button" class="campus-header__icon" :aria-label="t('home.openCommandPalette')" @click="showPalette = true">
          <Search :size="20" aria-hidden="true" />
        </button>
        <button
          type="button"
          class="campus-header__icon"
          :aria-label="t(isDark ? 'navigationAccessibility.lightMode' : 'navigationAccessibility.darkMode')"
          @click="toggleTheme"
        >
          <Sun v-if="isDark" :size="20" aria-hidden="true" />
          <Moon v-else :size="20" aria-hidden="true" />
        </button>
        <button type="button" class="campus-header__icon campus-header__inbox" :aria-current="isActive('/info') ? 'page' : undefined" @click="router.push('/info')">
          <Bell :size="20" aria-hidden="true" />
          <span class="sr-only">{{ t('tab.info') }}</span>
          <span v-if="messageBadge" class="campus-header__badge">{{ messageBadge }}</span>
        </button>

        <DropdownMenuRoot :modal="false">
          <DropdownMenuTrigger class="campus-header__account" :aria-label="t('navigationAccessibility.accountMenu')">
            <span v-if="accountName" aria-hidden="true">{{ accountName.charAt(0) }}</span>
            <UserRound v-else :size="18" aria-hidden="true" />
          </DropdownMenuTrigger>
          <DropdownMenuPortal>
            <DropdownMenuContent class="campus-account-menu" align="end" :side-offset="8">
              <p v-if="accountName" class="campus-account-menu__name">{{ accountName }}</p>
              <DropdownMenuItem
                v-for="item in accountItems"
                :key="item.path"
                class="campus-account-menu__item"
                @select="router.push(item.path)"
              >
                <component :is="item.icon" :size="18" aria-hidden="true" />
                {{ item.label }}
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenuPortal>
        </DropdownMenuRoot>
      </div>
    </div>
    <CommandPalette v-if="showPalette" :open="showPalette" @close="showPalette = false" />
  </header>
</template>

<style scoped>
.campus-header {
  position: sticky;
  top: 0;
  z-index: 48;
  background: var(--c-surface);
  box-shadow: 0 1px 0 var(--c-divider);
}

.campus-header--overlay {
  position: absolute;
  right: 0;
  left: 0;
  background: transparent;
  box-shadow: none;
}

.campus-header__inner {
  display: flex;
  height: var(--header-height, 68px);
  max-width: 1200px;
  align-items: center;
  gap: 36px;
  margin: 0 auto;
  padding: 0 40px;
}

.campus-header__brand {
  display: inline-flex;
  flex: none;
  align-items: center;
  gap: 10px;
  padding: 0;
  border: 0;
  background: none;
  color: var(--c-text-1);
  cursor: pointer;
  font-size: 19px;
  white-space: nowrap;
}

.campus-header__brand img { border-radius: 7px; }

.campus-header__nav {
  display: flex;
  min-width: 0;
  gap: 4px;
}

.campus-header__link {
  position: relative;
  min-height: 44px;
  padding: 0 13px;
  border: 0;
  border-radius: 6px;
  background: none;
  color: var(--c-text-1);
  cursor: pointer;
  font-size: 15px;
  white-space: nowrap;
}

.campus-header__link::after {
  position: absolute;
  right: 13px;
  bottom: 5px;
  left: 13px;
  height: 3px;
  background: var(--c-kapok);
  content: '';
  transform: scaleX(0);
  transition: transform 0.18s ease;
}

.campus-header__link:hover::after { transform: scaleX(0.4); }
.campus-header__link--active { font-weight: 600; }
.campus-header__link--active::after,
.campus-header__link--active:hover::after { transform: scaleX(1); }

.campus-header__actions {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-left: auto;
}

.campus-header__icon {
  position: relative;
  display: grid;
  width: 44px;
  height: 44px;
  place-items: center;
  border: 0;
  border-radius: 50%;
  background: none;
  color: var(--c-text-1);
  cursor: pointer;
}

.campus-header__inbox[aria-current] { color: var(--c-kapok); }
.campus-header__icon:hover { background: color-mix(in srgb, var(--c-text-1) 8%, transparent); }

.campus-header__badge {
  position: absolute;
  top: 3px;
  left: 23px;
  min-width: 18px;
  padding: 0 4px;
  border-radius: 9px;
  background: var(--c-danger);
  color: #FFFFFF;
  font-size: 12px;
  font-weight: 600;
  line-height: 18px;
  text-align: center;
}

[data-theme="dark"] .campus-header__badge { color: #2A0F0B; }

.campus-header__account {
  display: grid;
  width: 36px;
  height: 36px;
  margin-left: 6px;
  place-items: center;
  border: 0;
  border-radius: 50%;
  background: var(--c-primary-soft);
  color: var(--c-primary-ink);
  cursor: pointer;
  font-size: 14px;
  font-weight: 600;
}

.campus-header--overlay .campus-header__account { background: var(--c-surface); }

.campus-header button:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}

@media (max-width: 1160px) {
  .campus-header__inner { gap: 20px; padding: 0 24px; }
  .campus-header__link { padding: 0 9px; }
  .campus-header__link::after { right: 9px; left: 9px; }
}

@media (max-width: 1023px) {
  .campus-header:not(.campus-header--overlay) { background: var(--page-sky); box-shadow: none; }
  .campus-header__inner { height: 56px; padding: 0 12px 0 20px; }
  .campus-header__nav,
  .campus-header__inbox { display: none; }
  .campus-header--own-bar { display: none; }
  .campus-header__brand { min-height: 44px; font-size: 16px; }
  .campus-header__brand img { width: 26px; height: 26px; }
}
</style>

<style>
.campus-account-menu {
  z-index: 60;
  min-width: 190px;
  padding: 6px;
  border-radius: 8px;
  background: var(--c-surface-elevated);
  box-shadow: 0 0 0 1px var(--c-border), var(--shadow-lg);
}

.campus-account-menu__name {
  margin: 0;
  padding: 8px 12px 10px;
  color: var(--c-text-2);
  font-size: 13px;
}

.campus-account-menu__item {
  display: flex;
  min-height: 44px;
  align-items: center;
  gap: 12px;
  padding: 0 12px;
  border-radius: 6px;
  color: var(--c-text-1);
  cursor: pointer;
  font-size: 15px;
  outline: none;
}

.campus-account-menu__item[data-highlighted] { background: var(--c-primary-soft); color: var(--c-primary-ink); }
</style>
