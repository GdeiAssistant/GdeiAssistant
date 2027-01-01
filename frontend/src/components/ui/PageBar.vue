<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { ChevronLeft } from 'lucide-vue-next'
import { sceneryUrl } from '@/components/scenery/scenery.js'
import { useThemeMode } from '@/composables/useThemeMode'
import TranslationNotice from './TranslationNotice.vue'

const props = defineProps({
  title: { type: String, default: '' },
  /** Landmark that stands on the ground line beside the title; pages of one section share it */
  landmark: { type: String, default: '' },
  back: { type: Boolean, default: true }
})
defineEmits(['back'])

const { t } = useI18n()
const isDark = useThemeMode()
const artUrl = computed(() => (props.landmark ? sceneryUrl(`${props.landmark}-${isDark.value ? 'night' : 'day'}`) : ''))
</script>

<template>
  <header class="subpage-bar" :class="{ 'subpage-bar--art': artUrl, 'subpage-bar--action': $slots.action }">
    <div v-if="back || $slots.action" class="subpage-bar__row">
      <button v-if="back" type="button" class="subpage-bar__back" @click="$emit('back')">
        <ChevronLeft :size="18" aria-hidden="true" />
        <span>{{ t('common.back') }}</span>
      </button>
      <slot name="action" />
    </div>
    <div class="subpage-bar__main">
      <slot>
        <h1 v-if="title" class="subpage-bar__title">{{ title }}</h1>
      </slot>
      <TranslationNotice />
    </div>
    <span class="subpage-bar__hills" aria-hidden="true"></span>
    <img v-if="artUrl" class="subpage-bar__art" :class="`subpage-bar__art--${landmark}`" :src="artUrl" alt="" aria-hidden="true" />
  </header>
</template>

<style scoped>
.subpage-bar {
  --inset: 16px;
  position: relative;
  padding: 10px var(--inset) 14px;
}

.subpage-bar--art { display: flex; min-height: 104px; flex-direction: column; justify-content: flex-end; padding-bottom: 20px; }

/* Far hills and the ground line run across the whole window, whatever the column width. */
.subpage-bar__hills {
  position: absolute;
  bottom: 0;
  left: 50%;
  z-index: -1;
  width: 100vw;
  height: 100px;
  border-bottom: 1px solid color-mix(in srgb, var(--c-text-1) 12%, transparent);
  transform: translateX(-50%);
}

.subpage-bar__hills::before {
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, transparent 12%, var(--page-hill) 78%);
  content: '';
  -webkit-mask: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 1000 150' preserveAspectRatio='none'%3E%3Cpath d='M0 150C120 96 250 60 390 78S640 40 760 26S930 52 1000 34V150Z'/%3E%3C/svg%3E") 0 0 / 100% 100%;
  mask: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 1000 150' preserveAspectRatio='none'%3E%3Cpath d='M0 150C120 96 250 60 390 78S640 40 760 26S930 52 1000 34V150Z'/%3E%3C/svg%3E") 0 0 / 100% 100%;
}

.subpage-bar__row { display: flex; min-height: 40px; align-items: center; justify-content: space-between; gap: 16px; }

.subpage-bar__back {
  display: inline-flex;
  min-height: 40px;
  align-items: center;
  gap: 2px;
  margin-left: -4px;
  padding: 0 8px 0 0;
  border: 0;
  background: none;
  color: var(--c-text-2);
  cursor: pointer;
  font-size: 14px;
}

.subpage-bar__back:hover { color: var(--c-primary); }
.subpage-bar__back:focus-visible { outline: 2px solid var(--c-primary); outline-offset: 2px; }

.subpage-bar__title {
  margin: 0;
  color: var(--c-text-1);
  font-family: var(--font-display);
  font-size: 30px;
  font-weight: 900;
  line-height: 1.35;
  overflow-wrap: break-word;
  text-wrap: balance;
}

.subpage-bar--art .subpage-bar__main { max-width: calc(100% - 104px); }

.subpage-bar__art {
  position: absolute;
  right: calc(var(--inset) + 8px);
  bottom: 0;
  width: auto;
  height: 80px;
  pointer-events: none;
}

.subpage-bar__art--tower { right: calc(var(--inset) + 34px); height: 98px; }
.subpage-bar__art--diaolou { right: calc(var(--inset) + 24px); height: 92px; }
.subpage-bar__art--qilou { right: var(--inset); height: 68px; }
.subpage-bar__art--chenjiaci { right: var(--inset); height: 76px; }
.subpage-bar--action { padding-bottom: 26px; }
.subpage-bar--action .subpage-bar__art { right: calc(var(--inset) + 4px); height: 60px; }

@media (min-width: 768px) {
  .subpage-bar { --inset: 40px; padding-top: 26px; padding-bottom: 20px; }
  .subpage-bar__title { font-size: 34px; }
  .subpage-bar--art { min-height: 142px; padding-bottom: 26px; }
  .subpage-bar--art .subpage-bar__main { max-width: calc(100% - 190px); }
  .subpage-bar__art { right: calc(var(--inset) + 20px); height: 112px; }
  .subpage-bar__art--tower { right: calc(var(--inset) + 64px); height: 136px; }
  .subpage-bar__art--diaolou { right: calc(var(--inset) + 44px); height: 126px; }
  .subpage-bar__art--qilou { height: 96px; }
  .subpage-bar__art--chenjiaci { height: 104px; }
  .subpage-bar--action .subpage-bar__art { right: calc(var(--inset) + 128px); height: 104px; }
}
</style>
