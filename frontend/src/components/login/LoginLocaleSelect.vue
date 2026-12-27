<script setup>
import { useI18n } from 'vue-i18n'
import { LOCALE_OPTIONS, resolveSupportedLocale } from '@/constants/localeOptions'
import { setLocale } from '@/i18n'

const emit = defineEmits(['changed'])
const { t, locale } = useI18n()

// Browser language detection may be wrong, so let people switch before signing in.
async function onChange(event) {
  await setLocale(resolveSupportedLocale(event.target.value))
  emit('changed')
}
</script>

<template>
  <label class="login-locale">
    <span class="sr-only">{{ t('appearance.language.label') }}</span>
    <select :value="locale" @change="onChange">
      <option v-for="option in LOCALE_OPTIONS" :key="option.code" :value="option.code" :lang="option.code">{{ option.label }}</option>
    </select>
  </label>
</template>

<style scoped>
.login-locale {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--c-text-2);
  font-size: 13px;
}

.login-locale select {
  min-height: 36px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control, 10px);
  background: var(--c-surface);
  color: var(--c-text-1);
  font: inherit;
  font-size: 13px;
  padding: 0 8px;
}

.login-locale select:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}
</style>
