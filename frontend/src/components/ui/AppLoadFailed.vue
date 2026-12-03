<script setup>
import { CloudOff } from 'lucide-vue-next'
import { useI18n } from 'vue-i18n'
import AppEmpty from '@/components/ui/AppEmpty.vue'

const emit = defineEmits(['retry'])
const { t } = useI18n()
</script>

<template>
  <AppEmpty
    role="alert"
    :title="t('common.loadFailed')"
    :description="t('common.loadFailedHint')"
    :action-text="t('common.retry')"
    @action="emit('retry')"
  >
    <template #icon><CloudOff :size="26" aria-hidden="true" /></template>
  </AppEmpty>
</template>
