<script setup>
import PageBar from '@/components/ui/PageBar.vue'
import { BookUser, ChevronRight, Zap } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

const router = useRouter()
const { t } = useI18n()
const entries = [
  { path: '/data/electricity', titleKey: 'electricityFees.title', icon: Zap },
  { path: '/data/yellowpage', titleKey: 'yellowPage.title', icon: BookUser }
]
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <PageBar :title="t('feature.data.name')" landmark="qilou" @back="router.back()" />

    <div class="subpage-body max-w-lg mx-auto px-4 py-6">
      <button v-for="entry in entries" :key="entry.path" type="button" class="entry-row" @click="router.push(entry.path)">
        <span class="entry-row__icon"><component :is="entry.icon" :size="22" aria-hidden="true" /></span>
        <span class="entry-row__text"><strong>{{ t(entry.titleKey) }}</strong></span>
        <ChevronRight :size="18" aria-hidden="true" />
      </button>
    </div>
  </div>
</template>
