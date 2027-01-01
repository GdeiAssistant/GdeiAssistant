<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ChevronLeft, Plus } from 'lucide-vue-next'
import ModuleBanner from '@/components/scenery/ModuleBanner.vue'
import TranslationNotice from '@/components/ui/TranslationNotice.vue'
import CommunityTabbar from './CommunityTabbar.vue'

const props = defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  basePath: { type: String, required: true },
  tabs: { type: Array, required: true },
  publishPath: { type: String, default: '' }
})

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const moduleName = computed(() => props.basePath.replace(/^\//, ''))
const publishTarget = computed(() =>
  props.publishPath || props.tabs.find((tab) => tab.key === 'publish')?.path || props.basePath
)
const publishLabel = computed(() =>
  props.tabs.find((tab) => tab.path === publishTarget.value)?.label || t('community.defaultPublish')
)
// The banner opens the module; its other pages keep their own compact header.
const isLanding = computed(() => route.path === `${props.basePath}/home`)
const isPublishing = computed(() => route.path === publishTarget.value)
</script>

<template>
  <div class="community-module-layout" :class="{ 'community-module-layout--landing': isLanding }">
    <ModuleBanner v-if="isLanding" :name="moduleName" :title="title" :subtitle="subtitle" title-id="community-module-title">
      <template #nav>
        <button type="button" class="community-module-layout__back" :aria-label="t('common.back')" @click="router.push('/home')">
          <ChevronLeft :size="24" aria-hidden="true" />
        </button>
      </template>
    </ModuleBanner>

    <div class="community-module-layout__bar">
      <CommunityTabbar class="community-module-layout__tabs" :basePath="basePath" :tabs="tabs" />
      <button v-if="!isPublishing" type="button" class="community-module-layout__primary" @click="router.push(publishTarget)">
        <Plus :size="18" aria-hidden="true" />
        {{ publishLabel }}
      </button>
    </div>

    <main class="community-module-layout__main">
      <TranslationNotice v-if="isLanding" />
      <slot />
    </main>
  </div>
</template>

<style scoped>
.community-module-layout {
  min-height: calc(100vh - 68px);
  color: var(--c-text-1);
}

.community-module-layout__back { display: none; }

.community-module-layout__bar {
  display: flex;
  max-width: 1200px;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  margin: 0 auto;
  padding: 18px 40px 0;
}

.community-module-layout__primary {
  display: inline-flex;
  min-height: 44px;
  align-items: center;
  gap: 6px;
  padding: 0 20px 0 16px;
  border: 0;
  border-radius: var(--radius-control);
  background: var(--c-primary);
  color: var(--c-on-primary);
  cursor: pointer;
  font-size: 15px;
  font-weight: 600;
  transition: background-color 0.15s ease;
}

.community-module-layout__primary:hover { background: var(--c-primary-hover); }

.community-module-layout__main {
  max-width: 1200px;
  min-width: 0;
  margin: 0 auto;
  padding: 14px 40px 72px;
}

.community-module-layout:not(.community-module-layout--landing) .community-module-layout__main { max-width: 840px; }

.community-module-layout--landing .community-module-layout__main :deep(.community-header) { display: none; }
.community-module-layout__main :deep(.community-header) { --inset: 16px; padding-top: 6px; }

/* The banner above already shows this module's landmark. */
.community-module-layout--landing :deep(.app-empty__spot) { display: none; }
.community-module-layout__main :deep(.min-h-screen) { min-height: auto; }

.community-module-layout__main :deep(.pb-14),
.community-module-layout__main :deep(.pb-20) { padding-bottom: 0 !important; }

/* Lists scroll with the page on wide screens. */
.community-module-layout__main :deep(.overflow-y-auto) {
  height: auto !important;
  max-height: none !important;
  overflow: visible !important;
}

@media (max-width: 767px) {
  .community-module-layout__back {
    position: relative;
    display: grid;
    width: 44px;
    height: 44px;
    margin-left: -14px;
    place-items: center;
    border: 0;
    background: none;
    color: inherit;
    cursor: pointer;
  }

  .community-module-layout__bar { display: contents; }

  /* The bottom tab bar already offers publishing. */
  .community-module-layout__primary { display: none; }

  .community-module-layout__main {
    padding: 0 0 calc(80px + env(safe-area-inset-bottom, 0px));
  }

  .community-module-layout__main > .translation-notice { padding: 0 20px; }

}

@media (prefers-reduced-motion: reduce) {
  .community-module-layout__primary { transition: none; }
}
</style>
