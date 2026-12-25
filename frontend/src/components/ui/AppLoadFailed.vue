<script setup>
import { useI18n } from 'vue-i18n'
import AppButton from '@/components/ui/AppButton.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'

defineProps({
  /** Text and button only, for a failed part of a page */
  compact: { type: Boolean, default: false }
})
const emit = defineEmits(['retry'])
const { t } = useI18n()
</script>

<template>
  <div v-if="compact" class="load-failed" role="alert">
    <p class="load-failed__title display-serif">{{ t('common.loadFailed') }}</p>
    <p class="load-failed__hint">{{ t('common.loadFailedHint') }}</p>
    <AppButton variant="secondary" @click="emit('retry')">{{ t('common.retry') }}</AppButton>
  </div>
  <AppEmpty
    v-else
    category="error"
    role="alert"
    :title="t('common.loadFailed')"
    :description="t('common.loadFailedHint')"
    :action-text="t('common.retry')"
    @action="emit('retry')"
  />
</template>

<style scoped>
.load-failed { padding: 18px 0 6px; text-align: center; }
.load-failed__title { margin: 0; color: var(--c-text-1); font-size: 24px; line-height: 1.4; }
.load-failed__hint { margin: 4px 0 16px; color: var(--c-text-2); font-size: 15px; line-height: 1.6; }
</style>
