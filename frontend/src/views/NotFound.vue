<script setup>
import AppButton from '@/components/ui/AppButton.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { goBackOr } from '@/router/goBack'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

const router = useRouter()
const { t } = useI18n()

function goHome() {
  router.push('/home')
}

function goBack() {
  goBackOr(router, '/home')
}
</script>

<template>
  <main class="not-found">
    <AppEmpty category="no-results" :title="t('notFound.title')" :description="t('notFound.description')">
      <div class="not-found__actions">
        <AppButton variant="primary" @click="goHome">{{ t('tab.home') }}</AppButton>
        <AppButton variant="secondary" @click="goBack">{{ t('common.back') }}</AppButton>
      </div>
    </AppEmpty>
  </main>
</template>

<style scoped>
.not-found {
  display: grid;
  min-height: 100vh;
  place-items: center;
  padding: 24px;
  background-color: var(--c-bg);
}

.not-found__actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  margin-top: 22px;
}
</style>
