<script setup>
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { getSuggestionsOpen, SCHOOL_URL_UNSUPPORTED, suggestSchool } from '@/api/school.js'
import AppDialog from '@/components/ui/AppDialog.vue'
import AppInput from '@/components/ui/AppInput.vue'
import { useToast } from '@/composables/useToast'

const emit = defineEmits(['available'])
const { t } = useI18n()
const { success } = useToast()
const offered = ref(false)
const open = ref(false)
const url = ref('')
const error = ref('')
const submitting = ref(false)

onMounted(async () => {
  try {
    offered.value = (await getSuggestionsOpen())?.data === true
  } catch (_) {
    // Older or closed backends simply show no entry.
  }
})

function show() {
  url.value = ''
  error.value = ''
  open.value = true
}

function messageFor(failure) {
  if (failure?.errorCode === SCHOOL_URL_UNSUPPORTED) return t('loginPage.suggest.unsupported')
  if (failure?.status === 429) return t('loginPage.suggest.limited')
  return failure?.message || t('common.networkException')
}

async function submit() {
  if (submitting.value) return
  error.value = ''
  if (!url.value.trim()) {
    error.value = t('loginPage.suggest.required')
    return
  }
  submitting.value = true
  try {
    const available = (await suggestSchool(url.value.trim()))?.data === 'ALREADY_AVAILABLE'
    open.value = false
    success(t(available ? 'loginPage.suggest.available' : 'loginPage.suggest.accepted'))
    if (available) emit('available')
  } catch (failure) {
    error.value = messageFor(failure)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <button v-if="offered" type="button" class="school-suggestion" @click="show">{{ t('loginPage.suggest.action') }}</button>
  <AppDialog
    :open="open"
    :title="t('loginPage.suggest.title')"
    :confirm-text="t('loginPage.suggest.submit')"
    @close="open = false"
    @confirm="submit"
  >
    <form class="school-suggestion__form" novalidate @submit.prevent="submit">
      <p>{{ t('loginPage.suggest.description') }}</p>
      <AppInput
        v-model="url"
        :label="t('loginPage.suggest.label')"
        :error="error"
        placeholder="https://jw.example.edu.cn/jwglxt"
        name="school-url"
        inputmode="url"
        autocomplete="off"
        autocapitalize="none"
        spellcheck="false"
        maxlength="512"
      />
    </form>
  </AppDialog>
</template>

<style scoped>
.school-suggestion {
  min-height: 24px;
  padding: 0;
  border: 0;
  background: none;
  color: var(--c-primary);
  cursor: pointer;
  font: inherit;
  font-size: var(--ds-font-caption);
  text-align: right;
}

.school-suggestion:hover { color: var(--c-primary-hover); }
.school-suggestion:focus-visible { outline: 2px solid var(--c-primary); outline-offset: 2px; }
.school-suggestion__form { text-align: left; }
.school-suggestion__form p { margin: 0 0 16px; }
</style>
