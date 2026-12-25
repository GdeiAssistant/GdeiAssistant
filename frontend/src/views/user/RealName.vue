<script setup>
import PageBar from '@/components/ui/PageBar.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

const router = useRouter()
const { t } = useI18n()
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <!-- Sticky Header -->
    <PageBar :title="t('profile.realname')" landmark="frangipani" @back="router.back()" />

    <!-- Content -->
    <div class="subpage-body max-w-lg mx-auto px-4 py-6">
      <AppEmpty category="no-results" :title="t('realname.unavailableTitle')" :description="t('realname.unavailableDescription')" />
    </div>
  </div>
</template>
