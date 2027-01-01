<script setup>
import { useI18n } from 'vue-i18n'
import { Languages } from 'lucide-vue-next'
import { useMachineTranslation } from '@/composables/useMachineTranslation'

const { t } = useI18n()
const { translated, showsOriginal, toggleOriginal } = useMachineTranslation()
</script>

<template>
  <div class="translation-notice" role="status">
    <p v-if="translated || showsOriginal" class="translation-notice__bar">
      <span class="translation-notice__label">
        <Languages :size="16" aria-hidden="true" />
        {{ t(showsOriginal ? 'translation.original' : 'translation.machine') }}
      </span>
      <button type="button" class="translation-notice__switch" @click="toggleOriginal">
        {{ t(showsOriginal ? 'translation.showTranslation' : 'translation.showOriginal') }}
      </button>
    </p>
  </div>
</template>

<style scoped>
.translation-notice__bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0 12px;
  margin: 0;
  color: var(--c-text-2);
  font-size: 13px;
  line-height: 1.5;
}

.translation-notice__label { display: inline-flex; align-items: center; gap: 6px; }

.translation-notice__switch {
  min-height: 40px;
  padding: 0;
  border: 0;
  background: none;
  color: var(--c-primary);
  cursor: pointer;
  font: inherit;
  text-decoration: underline;
  text-underline-offset: 3px;
}

.translation-notice__switch:focus-visible { outline: 2px solid var(--c-primary); outline-offset: 2px; }
</style>
