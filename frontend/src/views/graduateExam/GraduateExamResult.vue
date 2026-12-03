<script setup>
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { isTemporaryFailure } from '@/utils/loadError'
import { ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { queryKaoyanScore } from '@/api/graduateExam'
import { useToast } from '@/composables/useToast'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { GraduationCap, ChevronLeft } from 'lucide-vue-next'
import AppButton from '@/components/ui/AppButton.vue'

const router = useRouter()
const route = useRoute()
const { t } = useI18n()
const { loading: showLoading, hideLoading } = useToast()
const scoreData = ref({})
const hasData = ref(false)
const isLoading = ref(true)
const loadFailed = ref(false)

function reQuery() {
  router.back()
}

function loadScore() {
  const { name, candidateNo, idNo } = route.query
  if (!name || !candidateNo || !idNo) {
    isLoading.value = false
    return
  }

  isLoading.value = true
  loadFailed.value = false
  showLoading(t('common.loading'))
  const payload = {
    name,
    examNumber: candidateNo,
    idNumber: idNo
  }

  queryKaoyanScore(payload)
    .then((res) => {
      const body = res && res.data ? res.data : res
      const targetData = body && typeof body === 'object'
        ? (body.data !== undefined ? body.data : body)
        : null

      if (targetData && targetData.totalScore !== undefined) {
        scoreData.value = targetData
        hasData.value = true
      } else {
        hasData.value = false
      }
    })
    .catch((e) => {
      hasData.value = false
      if (isTemporaryFailure(e)) loadFailed.value = true
    })
    .finally(() => {
      isLoading.value = false
      hideLoading()
    })
}

onMounted(loadScore)
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <!-- Sticky header -->
    <div class="subpage-bar">
      <button type="button" class="subpage-bar__back" @click="$router.back()">
        <ChevronLeft :size="18" aria-hidden="true" />
        <span>{{ t('common.back') }}</span>
      </button>
      <span class="subpage-bar__title">{{ t('graduateExam.title') }}</span>
      <span aria-hidden="true"></span>
    </div>

    <div class="subpage-body max-w-lg mx-auto px-4 py-6">
      <!-- Loading -->
      <AppLoading v-if="isLoading" :label="t('common.loading')" class="py-16" />

      <!-- Has data -->
      <template v-if="!isLoading && hasData">
        <!-- Total score highlight -->
        <div class="text-center mb-6">
          <p class="editorial-eyebrow text-[var(--c-primary)] mb-1">{{ t('graduateExam.totalScore') }}</p>
          <p class="editorial-serif tabular-num text-4xl font-bold text-[var(--c-primary)]">{{ scoreData.totalScore }}</p>
        </div>

        <!-- Score details ledger -->
        <div class="ui-panel bg-[var(--c-surface)] border border-[var(--c-border)] divide-y divide-[var(--c-divider)]">
          <div class="flex items-center justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-secondary)]">{{ t('graduateExam.name') }}</span>
            <span class="text-sm text-[var(--c-text)]">{{ scoreData.name ?? '—' }}</span>
          </div>
          <div class="flex items-center justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-secondary)]">{{ t('graduateExam.candidateNo') }}</span>
            <span class="font-mono tabular-num text-sm text-[var(--c-text)]">{{ scoreData.candidateNo ?? '—' }}</span>
          </div>
          <div class="flex items-center justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-secondary)]">{{ t('graduateExam.politics') }}</span>
            <span class="font-mono tabular-num text-sm font-semibold text-[var(--c-text)]">{{ scoreData.politics ?? '—' }}</span>
          </div>
          <div class="flex items-center justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-secondary)]">{{ t('graduateExam.foreignLanguage') }}</span>
            <span class="font-mono tabular-num text-sm font-semibold text-[var(--c-text)]">{{ scoreData.foreignLanguage ?? '—' }}</span>
          </div>
          <div class="flex items-center justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-secondary)]">{{ t('graduateExam.business1') }}</span>
            <span class="font-mono tabular-num text-sm font-semibold text-[var(--c-text)]">{{ scoreData.business1 ?? '—' }}</span>
          </div>
          <div class="flex items-center justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-secondary)]">{{ t('graduateExam.business2') }}</span>
            <span class="font-mono tabular-num text-sm font-semibold text-[var(--c-text)]">{{ scoreData.business2 ?? '—' }}</span>
          </div>
        </div>

        <!-- Re-query button -->
        <AppButton
          type="button"
          class="ui-btn-primary mt-6 w-full py-3 active:opacity-80 transition-opacity"
          @click="reQuery"
        >
          {{ t('graduateExam.reQuery') }}
        </AppButton>
      </template>

      <!-- No data -->
      <AppLoadFailed v-if="!isLoading && loadFailed" @retry="loadScore" />
      <div v-if="!isLoading && !hasData && !loadFailed" class="graduate-empty-shell">
        <AppEmpty
          :title="t('graduateExam.emptyTitle')"
          :description="t('graduateExam.emptyDescription')"
          :action-text="t('graduateExam.emptyAction')"
          @action="reQuery"
        >
          <template #icon>
            <GraduationCap :size="30" />
          </template>
        </AppEmpty>
      </div>
    </div>
  </div>
</template>

<style scoped>
.graduate-empty-shell {
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-primary-soft);
  box-shadow: none;
}
</style>
