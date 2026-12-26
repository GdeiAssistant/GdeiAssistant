<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { ChevronDown, CircleAlert, Info } from 'lucide-vue-next'
import SchoolSuggestion from './SchoolSuggestion.vue'

// The useSchoolPicker() instance owned by the login page
const props = defineProps({
  picker: { type: Object, required: true }
})

const { t } = useI18n()
const { schools, selectedId, isExperimental, signInOnly, unavailableSchool, selectionInvalid } = props.picker
const selectRef = ref(null)
const messageId = 'login-school-message'

// Name of the school the server just rejected; empty when there is no such error
const unavailableName = computed(() => unavailableSchool.value?.name || '')

const message = computed(() => {
  if (unavailableName.value) return t('loginPage.school.unavailableNamed', { school: unavailableName.value })
  if (signInOnly.value) return t('loginPage.school.signInOnly')
  return isExperimental.value ? t('loginPage.school.experimental') : ''
})

function onChange(event) {
  props.picker.selectSchool(event.target.value)
}

defineExpose({ focus: () => selectRef.value?.focus() })
</script>

<template>
  <div class="login-school">
    <div class="login-school__top">
      <label class="login-school__label" for="login-school">{{ t('loginPage.school.label') }}</label>
      <SchoolSuggestion @available="picker.loadSchools({ keepSelection: true })" />
    </div>
    <div class="login-school__control">
      <select
        id="login-school"
        ref="selectRef"
        :value="selectedId"
        name="school"
        :aria-invalid="selectionInvalid ? 'true' : undefined"
        :aria-describedby="message ? messageId : undefined"
        @change="onChange"
      >
        <option v-for="school in schools" :key="school.id" :value="school.id">
          {{ school.experimental ? `${school.name} · ${t('loginPage.school.experimentalTag')}` : school.name }}
        </option>
      </select>
      <ChevronDown class="login-school__chevron" :size="18" aria-hidden="true" />
    </div>
    <!-- Live region stays mounted so screen readers hear the note change with the selection -->
    <div aria-live="polite">
      <p
        v-if="message"
        :id="messageId"
        class="login-school__message"
        :class="{ 'login-school__message--error': unavailableName }"
      >
        <CircleAlert v-if="unavailableName" :size="15" aria-hidden="true" />
        <Info v-else :size="15" aria-hidden="true" />
        <span>{{ message }}</span>
      </p>
    </div>
  </div>
</template>

<style scoped>
/* Mirrors .login-field in Login.vue so the school control reads as one of the form fields */
.login-school {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.login-school__top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.login-school__label {
  color: var(--c-text-1);
  font-size: 13px;
  font-weight: 600;
}

.login-school__control {
  position: relative;
  display: flex;
  align-items: center;
  min-width: 0;
}

.login-school select {
  width: 100%;
  min-width: 0;
  min-height: 50px;
  padding: 0 44px 0 14px;
  overflow: hidden;
  border: 1px solid color-mix(in srgb, var(--c-text-2) 48%, var(--c-surface));
  border-radius: var(--radius-control);
  background: var(--c-surface);
  color: var(--c-text-1);
  font: inherit;
  font-size: 16px;
  text-overflow: ellipsis;
  white-space: nowrap;
  appearance: none;
  cursor: pointer;
  outline: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, background-color 0.15s ease;
}

.login-school select option {
  background: var(--c-surface);
  color: var(--c-text-1);
}

.login-school select:hover {
  border-color: color-mix(in srgb, var(--c-text-3) 50%, var(--c-border));
}

.login-school select:focus {
  border-color: var(--c-primary);
  background: var(--c-surface);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--c-primary) 18%, transparent);
}

.login-school select[aria-invalid='true'] {
  border-color: var(--c-danger);
}

.login-school select[aria-invalid='true']:focus {
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--c-danger) 18%, transparent);
}

.login-school__chevron {
  position: absolute;
  right: 14px;
  color: var(--c-text-3);
  pointer-events: none;
}

.login-school__message {
  display: grid;
  grid-template-columns: 15px minmax(0, 1fr);
  gap: 6px;
  align-items: start;
  margin: 2px 0 0;
  color: var(--c-text-2);
  font-size: var(--ds-font-caption);
  line-height: 1.6;
}

.login-school__message svg {
  margin-top: 0.2em;
  color: var(--c-text-3);
}

.login-school__message--error,
.login-school__message--error svg {
  color: var(--c-danger-ink);
}

@media (max-width: 900px) {
  .login-school select {
    background: var(--c-surface);
  }
}

@media (prefers-reduced-motion: reduce) {
  .login-school select {
    transition: none;
  }
}
</style>
