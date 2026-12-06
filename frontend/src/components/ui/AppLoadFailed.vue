<script setup>
import { useI18n } from 'vue-i18n'
import AppEmpty from '@/components/ui/AppEmpty.vue'

const emit = defineEmits(['retry'])
const { t } = useI18n()
</script>

<template>
  <AppEmpty
    category="error"
    role="alert"
    :title="t('common.loadFailed')"
    :description="t('common.loadFailedHint')"
    :action-text="t('common.retry')"
    @action="emit('retry')"
  />
</template>
