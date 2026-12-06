<script setup>
import { getUserdataState, postUserdataExport, postUserdataDownload } from "../../api/userdataEndpoints.js"

import { ChevronLeft } from 'lucide-vue-next'
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useToast } from '@/composables/useToast'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import {
  EXPORT_STATUS,
  getDownloadStatusDescription,
  getDownloadStatusTitle,
} from './downloadSupport'

const router = useRouter()
const { success: toastSuccess } = useToast()
const { t } = useI18n()

const exportStatus = ref(EXPORT_STATUS.NOT_EXPORT)
const loadingState = ref(true)
const loadFailed = ref(false)
let stateKnown = false
const exporting = ref(false)
const downloading = ref(false)
let pollTimerId = null

function stopPolling() {
  if (pollTimerId) {
    clearInterval(pollTimerId)
    pollTimerId = null
  }
}

function startPolling() {
  if (pollTimerId) return
  pollTimerId = setInterval(() => {
    void loadExportState()
  }, 3000)
}

async function loadExportState() {
  if (!stateKnown) {
    loadingState.value = true
    loadFailed.value = false
  }
  try {
    const res = await getUserdataState()
    const nextStatus = Number(res?.data ?? EXPORT_STATUS.NOT_EXPORT)
    exportStatus.value = nextStatus
    stateKnown = true
    if (nextStatus === EXPORT_STATUS.EXPORTING) {
      startPolling()
    } else {
      stopPolling()
    }
  } catch (e) {
    // 已取得过状态时，刷新失败保留当前状态
    if (!stateKnown && e?.status !== 404) loadFailed.value = true
  } finally {
    loadingState.value = false
  }
}

async function handleStartExport() {
  if (exporting.value || exportStatus.value === EXPORT_STATUS.EXPORTING) return
  exporting.value = true
  try {
    await postUserdataExport()
    exportStatus.value = EXPORT_STATUS.EXPORTING
    startPolling()
    toastSuccess(t('downloadPage.toast.exportStarted'))
  } catch (e) {
    await loadExportState()
  } finally {
    exporting.value = false
  }
}

async function handleDownload() {
  if (downloading.value) return
  downloading.value = true
  try {
    const res = await postUserdataDownload()
    const url = typeof res?.data === 'string' ? res.data : ''
    if (!url) return
    const popup = window.open(url, '_blank', 'noopener')
    if (!popup) {
      window.location.href = url
    }
    toastSuccess(t('downloadPage.toast.downloadStarted'))
  } finally {
    downloading.value = false
  }
}

const statusTitle = computed(() => getDownloadStatusTitle(t, exportStatus.value, loadingState.value))
const statusDescription = computed(() => getDownloadStatusDescription(t, exportStatus.value, loadingState.value))

onMounted(async () => {
  await loadExportState()
})

onUnmounted(() => {
  stopPolling()
})
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)] pb-6">
    <div class="subpage-bar">
      <button type="button" class="subpage-bar__back" @click="router.back()">
        <ChevronLeft :size="18" aria-hidden="true" />
        <span>{{ t('about.back') }}</span>
      </button>
      <h1 class="subpage-bar__title">{{ t('profile.downloadData') }}</h1>
      <span aria-hidden="true"></span>
    </div>

    <div class="subpage-body max-w-lg mx-auto px-4 py-6">
      <AppLoadFailed v-if="loadFailed" @retry="loadExportState" />
      <div v-if="!loadFailed" class="bg-[var(--c-surface)] rounded-xl shadow-sm p-6 text-center mb-4">
        <AppEmpty
          v-if="!loadingState && exportStatus === EXPORT_STATUS.EXPORTED"
          category="done"
          class="download-page-done"
          :title="statusTitle"
          :description="statusDescription"
        />
        <template v-else>
          <div class="flex justify-center items-center w-20 h-20 mx-auto mb-5">
            <div v-if="loadingState || exportStatus === EXPORT_STATUS.EXPORTING" class="download-page-loading w-12 h-12 border-3 border-[var(--c-border)] rounded-full animate-spin"></div>
            <svg v-else class="w-full h-full" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
              <path d="M14 2H6C5.46957 2 4.96086 2.21071 4.58579 2.58579C4.21071 2.96086 4 3.46957 4 4V20C4 20.5304 4.21071 21.0391 4.58579 21.4142C4.96086 21.7893 5.46957 22 6 22H18C18.5304 22 19.0391 21.7893 19.4142 21.4142C19.7893 21.0391 20 20.5304 20 20V8L14 2Z" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" />
              <path d="M14 2V8H20" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" />
              <path d="M16 13H8" stroke="currentColor" stroke-width="2" stroke-linecap="round" />
              <path d="M16 17H8" stroke="currentColor" stroke-width="2" stroke-linecap="round" />
              <path d="M10 9H8" stroke="currentColor" stroke-width="2" stroke-linecap="round" />
            </svg>
          </div>

          <h2 class="text-lg font-medium text-[var(--c-text-1)] mb-5">{{ statusTitle }}</h2>
          <p class="text-sm leading-relaxed text-[var(--c-text-2)] text-left mb-3">{{ statusDescription }}</p>
        </template>
        <p class="text-sm leading-relaxed text-[var(--c-text-1)] font-medium text-left mb-3">{{ t('downloadPage.privacyNotice') }}</p>
        <p class="text-callout leading-relaxed text-[var(--c-text-3)] text-left mt-4 pt-4 border-t border-[var(--c-divider)]">{{ t('downloadPage.frequencyNotice') }}</p>
      </div>

      <div v-if="!loadFailed" class="bg-[var(--c-surface)] rounded-xl shadow-sm p-5">
        <div v-if="loadingState">
          <button type="button" class="download-page-primary-action w-full rounded-lg text-white font-medium py-2.5 opacity-60 cursor-not-allowed" disabled>
            {{ t('downloadPage.actions.checking') }}
          </button>
        </div>

        <div v-else-if="exportStatus === EXPORT_STATUS.NOT_EXPORT">
          <button
            type="button"
            class="download-page-primary-action w-full rounded-lg text-white font-medium py-2.5 cursor-pointer disabled:opacity-60 disabled:cursor-not-allowed"
            :disabled="exporting"
            @click="handleStartExport"
          >
            {{ exporting ? t('downloadPage.actions.starting') : t('downloadPage.actions.start') }}
          </button>
        </div>

        <div v-else-if="exportStatus === EXPORT_STATUS.EXPORTING" class="space-y-3">
          <button type="button" class="download-page-primary-action w-full rounded-lg text-white font-medium py-2.5 opacity-60 cursor-not-allowed flex items-center justify-center" disabled>
            <span class="w-5 h-5 border-2 border-white/30 border-t-white rounded-full animate-spin mr-2"></span>
            {{ t('downloadPage.actions.exporting') }}
          </button>
          <button
            type="button"
            class="w-full rounded-lg bg-[var(--c-surface)] text-[var(--c-text-1)] font-medium py-2.5 border border-[var(--c-border)] cursor-pointer"
            @click="loadExportState"
          >{{ t('downloadPage.actions.refresh') }}</button>
        </div>

        <div v-else>
          <p class="download-page-success-text text-sm text-center mb-3">&#10003; {{ t('downloadPage.exportedHint') }}</p>
          <button
            type="button"
            class="download-page-primary-action w-full rounded-lg text-white font-medium py-2.5 cursor-pointer disabled:opacity-60 disabled:cursor-not-allowed"
            :disabled="downloading"
            @click="handleDownload"
          >
            {{ downloading ? t('downloadPage.actions.downloading') : t('downloadPage.actions.download') }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.download-page-loading {
  border-top-color: var(--c-primary);
}

.download-page-done {
  min-height: 0;
  padding: 12px 0 20px;
}

.download-page-primary-action {
  background: var(--c-primary);
  box-shadow: none;
}

.download-page-success-text {
  color: var(--c-primary);
}
</style>
