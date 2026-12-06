<script setup>
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

const router = useRouter()
const { t } = useI18n()

function goHome() {
  router.push('/home')
}

function goBack() {
  if (window.history.state?.back) {
    router.back()
  } else {
    router.push('/home')
  }
}
</script>

<template>
  <main class="not-found">
    <section class="not-found__card">
      <p class="not-found__code tabular-num">404</p>
      <h1 class="editorial-serif">{{ t('notFound.title') }}</h1>
      <p class="not-found__desc">{{ t('notFound.description') }}</p>
      <div class="not-found__actions">
        <button type="button" class="not-found__btn not-found__btn--primary" @click="goHome">
          {{ t('tab.home') }}
        </button>
        <button type="button" class="not-found__btn" @click="goBack">
          {{ t('common.back') }}
        </button>
      </div>
    </section>
  </main>
</template>

<style scoped>
.not-found {
  display: grid;
  place-items: center;
  min-height: 100vh;
  padding: 24px;
  background-color: var(--c-bg);
  background-image: var(--paper-noise);
  background-repeat: repeat;
}

.not-found__card {
  max-width: 400px;
  width: 100%;
  padding: 32px 28px;
  border: 1px solid var(--c-border);
  border-radius: 14px;
  background: var(--c-surface);
  text-align: center;
}

.not-found__code {
  margin: 0;
  font-size: 40px;
  font-weight: 700;
  color: var(--c-primary-ink);
}

.not-found__card h1 {
  margin: 8px 0 0;
  font-size: var(--ds-font-title);
  color: var(--c-text-1);
}

.not-found__desc {
  margin: 10px 0 0;
  font-size: var(--ds-font-callout);
  color: var(--c-text-2);
}

.not-found__actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  margin-top: 22px;
}

.not-found__btn {
  height: 40px;
  padding: 0 18px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-surface);
  color: var(--c-text-1);
  font-size: var(--ds-font-callout);
  font-weight: 600;
  cursor: pointer;
}

.not-found__btn--primary {
  border-color: var(--c-primary);
  background: var(--c-primary);
  color: var(--c-on-primary);
}
</style>
