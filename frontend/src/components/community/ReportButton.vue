<script setup>
import { ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import AppDialog from '@/components/ui/AppDialog.vue'
import { postModerationReport } from '@/api/moderationEndpoints.js'
import { useToast } from '@/composables/useToast'

// The dialog is a second root node, so attributes must be passed to the button by hand.
defineOptions({ inheritAttrs: false })

const props = defineProps({
  /** Module code of the moderation queue, e.g. `topic`; `social` reports a user by public id */
  module: { type: String, required: true },
  targetId: { type: [String, Number], required: true }
})

const REASONS = ['spam', 'abuse', 'sexual', 'fraud', 'privacy', 'other']

const { t } = useI18n()
const { success } = useToast()
const fieldId = useId()
const open = ref(false)
const submitting = ref(false)
const reason = ref(REASONS[0])
const detail = ref('')

function show() {
  reason.value = REASONS[0]
  detail.value = ''
  open.value = true
}

async function submit() {
  if (submitting.value) return
  submitting.value = true
  try {
    await postModerationReport({
      module: props.module,
      targetId: String(props.targetId),
      reason: reason.value,
      detail: detail.value.trim()
    })
    open.value = false
    success(t('report.success'))
  } catch (_) {
    // The request layer has already shown the error; keep what was typed.
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <button type="button" v-bind="$attrs" class="report-button" @click="show">{{ t('report.action') }}</button>
  <AppDialog
    :open="open"
    :title="t(module === 'social' ? 'report.titleUser' : 'report.title')"
    :confirm-text="t('report.submit')"
    @close="open = false"
    @confirm="submit"
  >
    <fieldset class="report-reasons">
      <legend class="sr-only">{{ t('report.reason') }}</legend>
      <label v-for="code in REASONS" :key="code" class="report-reason">
        <input v-model="reason" type="radio" :name="fieldId" :value="code" />
        <span>{{ t(`report.reasons.${code}`) }}</span>
      </label>
    </fieldset>
    <label class="report-detail-label" :for="`${fieldId}-detail`">{{ t('report.detail') }}</label>
    <textarea
      :id="`${fieldId}-detail`"
      v-model="detail"
      class="ui-control report-detail"
      maxlength="300"
      :placeholder="t('report.detailPlaceholder')"
    ></textarea>
  </AppDialog>
</template>

<style scoped>
.report-button {
  min-height: 40px;
  padding: 0;
  border: 0;
  background: none;
  color: var(--c-text-2);
  cursor: pointer;
  font-size: 14px;
}

.report-button:hover { color: var(--c-primary); }
.report-button:focus-visible { outline: 2px solid var(--c-primary); outline-offset: 2px; }
.report-reasons { margin: 0; padding: 0; border: 0; text-align: left; }

.report-reason {
  display: flex;
  min-height: 44px;
  align-items: center;
  gap: 10px;
  border-bottom: 1px solid var(--c-border);
  color: var(--c-text-1);
  cursor: pointer;
  font-size: 15px;
}

.report-reason input { width: 18px; height: 18px; accent-color: var(--c-primary); }
.report-detail-label { display: block; margin: 16px 0 6px; color: var(--c-text-2); font-size: 14px; text-align: left; }
.report-detail { width: 100%; padding: 10px 12px; font-size: 15px; resize: vertical; }
</style>
