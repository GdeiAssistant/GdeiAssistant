<script setup>
import PageBar from '@/components/ui/PageBar.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

const router = useRouter()
const { t } = useI18n()
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <!-- Sticky Header -->
    <PageBar :title="t('profile.changePassword')" landmark="frangipani" @back="router.back()" />

    <!-- Content -->
    <div class="subpage-body max-w-lg mx-auto px-4 py-6">
      <AppEmpty category="no-results" :title="t('profile.passwordUnavailableTitle')" :description="t('profile.passwordNotAvailable')" />
    </div>
  </div>
</template>
