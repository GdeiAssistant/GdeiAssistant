<script setup>
import PageBar from '@/components/ui/PageBar.vue'
import { computed, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { queryCardInfo, reportCardLost } from '@/api/card'
import { useToast } from '@/composables/useToast'
import { sceneryUrl } from '@/components/scenery/scenery.js'
import AppButton from '@/components/ui/AppButton.vue'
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
const streetUrl = sceneryUrl('street-line')
const facts = computed(() => [
  { label: t('card.info.field.number'), value: info.value?.number },
  { label: t('card.info.field.interimBalance'), value: info.value?.cardInterimBalance },
  { label: t('card.info.field.lostState'), value: info.value?.cardLostState },
  { label: t('card.info.field.freezeState'), value: info.value?.cardFreezeState }
])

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
    <PageBar :title="t('card.title')" @back="$router.back()" />

    <div v-if="info || loadFailed" class="subpage-body card-layout max-w-3xl mx-auto px-4 py-6">
      <AppLoadFailed v-if="loadFailed" class="mb-6" @retry="loadInfo" />
      <template v-else>
        <section class="campus-card" :style="{ '--street': `url(${streetUrl})` }">
          <p class="campus-card__label">{{ t('card.info.balanceTitle') }}</p>
          <p class="campus-card__balance display-serif tabular-num">{{ info.cardBalance ?? '--' }}</p>
          <p class="campus-card__holder">
            <span>{{ info.name || '--' }}</span>
            <span class="tabular-num">{{ info.cardNumber ?? '--' }}</span>
          </p>
        </section>

        <dl class="card-facts">
          <div v-for="fact in facts" :key="fact.label">
            <dt>{{ fact.label }}</dt>
            <dd class="tabular-num">{{ fact.value ?? '--' }}</dd>
          </div>
        </dl>
      </template>

      <!-- 查询失败时也保留挂失入口 -->
      <div class="card-actions">
        <AppButton v-if="!loadFailed" variant="secondary" @click="router.push('/card/records')">{{ t('card.action.records.title') }}</AppButton>
        <AppButton variant="secondary" @click="onReportLoss">{{ t('card.info.reportPromptLink') }}</AppButton>
      </div>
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

<style scoped>
.campus-card {
  position: relative;
  display: flex;
  min-height: 218px;
  max-width: 440px;
  flex-direction: column;
  margin: 0 auto;
  padding: 22px 24px 64px;
  overflow: hidden;
  border-radius: 14px;
  background: var(--c-band);
  color: var(--c-on-band);
}

/* The arcade street as a quiet silhouette along the bottom edge. */
.campus-card::after {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 46px;
  background: color-mix(in srgb, var(--c-on-band) 30%, transparent);
  content: '';
  -webkit-mask: var(--street) 0 100% / auto 100% repeat-x;
  mask: var(--street) 0 100% / auto 100% repeat-x;
}

.campus-card__label { margin: 0; color: var(--c-on-band-muted); font-size: 14px; }
.campus-card__balance { margin: 2px 0 auto; font-size: 48px; line-height: 1.25; }

.campus-card__holder {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 2px 16px;
  margin: 18px 0 0;
  font-size: 15px;
}

.card-facts { max-width: 440px; margin: 18px auto 0; }
.card-facts > div { display: flex; justify-content: space-between; gap: 16px; padding: 13px 0; border-bottom: 1px solid var(--c-divider); }
.card-facts dt { color: var(--c-text-2); font-size: 15px; }
.card-facts dd { margin: 0; color: var(--c-text-1); font-size: 15px; font-weight: 600; text-align: right; }

.card-actions { display: flex; max-width: 440px; gap: 12px; margin: 22px auto 0; }
.card-actions > * { flex: 1; }

@media (min-width: 768px) {
  .card-layout { display: grid; grid-template-columns: minmax(0, 400px) minmax(0, 1fr); align-items: start; gap: 0 48px; }
  .campus-card { width: 100%; grid-row: span 2; }
  .card-facts { width: 100%; max-width: none; margin-top: -8px; }
  .card-actions { width: 100%; max-width: none; }
}
</style>
