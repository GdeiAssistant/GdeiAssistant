<script setup>
import { ChevronLeft } from 'lucide-vue-next'
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { queryCardInfo, reportCardLost } from '@/api/card'
import { useToast } from '@/composables/useToast'
import AppInput from '@/components/ui/AppInput.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'

const router = useRouter()
const { t } = useI18n()
const { success: showSuccess, error: showError, loading: showLoading, hideLoading } = useToast()
const info = ref(null)
const loading = ref(false)
const loadFailed = ref(false)
const submitLoading = ref(false)
const showPasswordDialog = ref(false)
const verifyPassword = ref('')

function onReportLoss() {
  verifyPassword.value = ''
  showPasswordDialog.value = true
}

function closePasswordDialog() {
  showPasswordDialog.value = false
  verifyPassword.value = ''
}

function confirmReportLoss() {
  const pwd = (verifyPassword.value || '').trim()
  if (!pwd) {
    showError(t('card.info.passwordRequired'))
    return
  }
  if (!/^\d+$/.test(pwd)) {
    showError(t('card.info.passwordDigitsOnly'))
    return
  }
  closePasswordDialog()
  submitLoading.value = true
  showLoading(t('card.info.submitting'))
  reportCardLost(pwd)
    .then(() => {
      submitLoading.value = false
      hideLoading()
      showSuccess(t('card.info.reportSuccess'))
      if (info.value) info.value = { ...info.value, cardLostState: t('card.info.reportedState') }
    })
    .catch(() => {
      submitLoading.value = false
      hideLoading()
    })
}

function loadInfo() {
  loading.value = true
  loadFailed.value = false
  showLoading(t('common.loading'))
  queryCardInfo()
    .then((res) => {
      const body = res && res.data ? res.data : res
      const data =
        body && typeof body === 'object'
          ? body.data !== undefined
            ? body.data
            : body
          : null
      info.value = data || null
      loadFailed.value = !data
    })
    .catch(() => {
      info.value = null
      loadFailed.value = true
    })
    .finally(() => {
      loading.value = false
      hideLoading()
    })
}

onMounted(loadInfo)
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <div class="subpage-bar">
      <button type="button" class="subpage-bar__back" @click="$router.back()">
        <ChevronLeft :size="18" aria-hidden="true" />
        <span>{{ t('common.back') }}</span>
      </button>
      <span class="subpage-bar__title">{{ t('card.info.title') }}</span>
      <span aria-hidden="true"></span>
    </div>

    <div class="subpage-body max-w-lg mx-auto px-4 py-6" v-if="info || loadFailed">
      <AppLoadFailed v-if="loadFailed" class="mb-6" @retry="loadInfo" />
      <template v-else>
      <!-- Balance highlight panel -->
      <div class="ui-panel bg-[var(--c-surface)] p-6 border border-[var(--c-border)] mb-5">
        <div class="text-center">
          <div class="editorial-eyebrow mb-2">{{ t('card.info.balanceTitle') }}</div>
          <div class="editorial-serif tabular-num text-3xl font-bold text-[var(--c-primary)]">{{ info.cardBalance ?? '--' }}</div>
          <div class="tabular-num text-xs text-[var(--c-text-3)] mt-2">{{ t('card.info.interimBalance') }}{{ info.cardInterimBalance ?? '--' }}</div>
        </div>
      </div>

      <!-- Basic ledger info -->
      <div class="ui-panel bg-[var(--c-surface)] border border-[var(--c-border)] mb-4">
        <div class="px-4 py-2.5 border-b border-[var(--c-divider)]">
          <span class="editorial-eyebrow">{{ t('card.info.basicInfoTitle') }}</span>
        </div>
        <div class="divide-y divide-[var(--c-divider)]">
          <div class="flex justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-2)]">{{ t('card.info.field.name') }}</span>
            <span class="text-sm font-medium">{{ info.name || '--' }}</span>
          </div>
          <div class="flex justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-2)]">{{ t('card.info.field.number') }}</span>
            <span class="text-sm font-medium font-mono tabular-num">{{ info.number ?? '--' }}</span>
          </div>
          <div class="flex justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-2)]">{{ t('card.info.field.cardNumber') }}</span>
            <span class="text-sm font-medium font-mono tabular-num">{{ info.cardNumber ?? '--' }}</span>
          </div>
        </div>
      </div>

      <!-- Status ledger -->
      <div class="ui-panel bg-[var(--c-surface)] border border-[var(--c-border)] mb-6">
        <div class="px-4 py-2.5 border-b border-[var(--c-divider)]">
          <span class="editorial-eyebrow">{{ t('card.info.statusTitle') }}</span>
        </div>
        <div class="divide-y divide-[var(--c-divider)]">
          <div class="flex justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-2)]">{{ t('card.info.field.lostState') }}</span>
            <span class="text-sm font-medium">{{ info.cardLostState ?? '--' }}</span>
          </div>
          <div class="flex justify-between px-4 py-3">
            <span class="text-sm text-[var(--c-text-2)]">{{ t('card.info.field.freezeState') }}</span>
            <span class="text-sm font-medium">{{ info.cardFreezeState ?? '--' }}</span>
          </div>
        </div>
      </div>

      </template>

      <!-- 查询失败时也保留挂失入口 -->
      <p class="text-center text-sm text-[var(--c-text-2)]">
        {{ t('card.info.reportPromptPrefix') }}
        <a href="javascript:" class="text-[var(--c-primary)] font-medium" @click.prevent="onReportLoss">{{ t('card.info.reportPromptLink') }}</a>
      </p>
    </div>

    <!-- 挂失验证弹窗 -->
    <Teleport to="body">
      <template v-if="showPasswordDialog">
        <div class="ui-scrim fixed inset-0 z-50 bg-black/50" @click="closePasswordDialog"></div>
        <div class="ui-modal fixed z-50 top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-[320px] bg-[var(--c-surface)] rounded-2xl overflow-hidden shadow-xl">
          <div class="px-5 pt-6 pb-3 text-center">
            <h3 class="text-base font-bold">{{ t('card.info.dialogTitle') }}</h3>
          </div>
          <div class="px-5 pb-5">
            <p class="text-sm text-[var(--c-text-2)] mb-3">{{ t('card.info.dialogDescription') }}</p>
            <AppInput
              v-model="verifyPassword"
              type="password"
              :placeholder="t('card.info.dialogPlaceholder')"
              maxlength="20"
              @keyup.enter="confirmReportLoss"
            />
          </div>
          <div class="flex border-t border-[var(--c-border)]">
            <button
              class="flex-1 py-3.5 text-center text-sm text-[var(--c-text-2)] border-r border-[var(--c-border)]"
              @click="closePasswordDialog"
            >{{ t('common.cancel') }}</button>
            <button
              class="flex-1 py-3.5 text-center text-sm font-semibold text-[var(--c-primary)]"
              @click="confirmReportLoss"
            >{{ t('common.confirm') }}</button>
          </div>
        </div>
      </template>
    </Teleport>
  </div>
</template>
