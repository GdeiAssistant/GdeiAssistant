<script setup>
import { computed, useAttrs, useId } from 'vue'

defineOptions({ inheritAttrs: false })

const props = defineProps({
  label: {
    type: String,
    default: '',
  },
  modelValue: {
    type: String,
    default: '',
  },
  placeholder: {
    type: String,
    default: '',
  },
  type: {
    type: String,
    default: 'text',
  },
  error: {
    type: String,
    default: '',
  },
})

defineEmits(['update:modelValue'])

const generatedId = useId()
// class/style go to the wrapper (layout); everything else (maxlength, inputmode, listeners...) to the input.
const attrs = useAttrs()
const inputId = computed(() => attrs.id || generatedId)
const errorId = computed(() => `${inputId.value}-error`)
const inputAttrs = computed(() => {
  const { class: _class, style: _style, id: _id, ...rest } = attrs
  return rest
})
</script>

<template>
  <div class="app-input" :class="$attrs.class" :style="$attrs.style">
    <label v-if="label" :for="inputId" class="app-input__label">
      {{ label }}
    </label>
    <input
      :id="inputId"
      v-bind="inputAttrs"
      :type="type"
      :value="modelValue"
      :placeholder="placeholder"
      :aria-invalid="props.error ? 'true' : undefined"
      :aria-describedby="props.error ? errorId : undefined"
      class="app-input__control"
      @input="$emit('update:modelValue', $event.target.value)"
    />
    <p v-if="error" :id="errorId" role="alert" class="app-input__error">
      {{ error }}
    </p>
  </div>
</template>

<style scoped>
.app-input__label {
  display: block;
  margin-bottom: 6px;
  color: var(--c-text-1);
  font-size: 13px;
  font-weight: 600;
}

.app-input__control {
  width: 100%;
  min-height: 44px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-surface);
  color: var(--c-text-1);
  font-size: var(--ds-font-callout);
  outline: none;
  padding: 0 14px;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.app-input__control:focus {
  border-color: var(--c-primary);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--c-primary) 18%, transparent);
}

.app-input__error {
  margin-top: 6px;
  color: var(--c-danger);
  font-size: var(--ds-font-caption);
}
</style>
