<script setup>
import AppButton from '@/components/ui/AppButton.vue'
import { useThemeMode } from '@/composables/useThemeMode'
import { sceneryUrl } from '@/components/scenery/scenery.js'
import { EMPTY_CATEGORIES, EMPTY_CATEGORY_MOTIFS } from '@/components/ui/motifs.js'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

const props = defineProps({
  category: {
    type: String,
    default: '',
    validator: (value) => value === '' || EMPTY_CATEGORIES.includes(value),
  },
  icon: {
    type: String,
    default: '',
  },
  title: {
    type: String,
    default: '',
  },
  description: {
    type: String,
    default: '',
  },
  actionText: {
    type: String,
    default: '',
  },
  accent: {
    type: String,
    default: 'var(--c-primary)',
  },
  actionVariant: {
    type: String,
    default: 'secondary',
    validator: (value) => ['primary', 'secondary'].includes(value),
  },
})

const emit = defineEmits(['action'])
const { t } = useI18n()

const motifSpec = computed(() => (props.category ? EMPTY_CATEGORY_MOTIFS[props.category] || null : null))

const isDark = useThemeMode()
const motifUrl = computed(() => motifSpec.value && sceneryUrl(`${motifSpec.value.motif}-${isDark.value ? 'night' : 'day'}`))

const actionStyle = computed(() => {
  if (props.actionVariant !== 'primary') return null
  return {
    '--c-primary': 'var(--empty-accent)',
    '--c-primary-hover': 'color-mix(in srgb, var(--empty-accent) 82%, black)',
  }
})
</script>

<template>
  <div class="app-empty" :style="{ '--empty-accent': props.accent }">
    <div
      v-if="motifSpec"
      class="app-empty__spot"
      :data-category="props.category"
      aria-hidden="true"
    >
      <img
        class="app-empty__motif"
        :src="motifUrl"
        :data-motif="motifSpec.motif"
        :style="{ height: motifSpec.height }"
        alt=""
      />
    </div>
    <div v-else class="app-empty__icon">
      <slot name="icon" />
    </div>
    <p class="app-empty__title">{{ props.title || t('common.noData') }}</p>
    <p v-if="description" class="app-empty__description">
      {{ description }}
    </p>
    <AppButton
      v-if="actionText"
      :variant="props.actionVariant"
      class="app-empty__action mt-4"
      :style="actionStyle"
      @click="emit('action')"
    >
      {{ actionText }}
    </AppButton>
    <slot />
  </div>
</template>

<style scoped>
.app-empty {
  display: flex;
  min-height: 220px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 48px 24px;
  text-align: center;
}

.app-empty__spot {
  display: flex;
  min-width: 168px;
  margin-bottom: 22px;
  justify-content: center;
  border-bottom: 1px solid var(--c-border);
}

.app-empty__motif { width: auto; }

.app-empty__icon {
  display: grid;
  width: 56px;
  height: 56px;
  margin-bottom: 16px;
  place-items: center;
  border-radius: var(--radius-card);
  background: color-mix(in srgb, var(--empty-accent) 12%, var(--c-surface));
  color: var(--empty-accent);
  font-size: var(--ds-font-display);
}

.app-empty__title {
  margin: 0;
  color: var(--c-text-1);
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 900;
  line-height: 1.5;
  text-wrap: balance;
}

.app-empty__description {
  max-width: 360px;
  margin: 6px 0 0;
  color: var(--c-text-2);
  font-size: 15px;
  line-height: 1.6;
  text-wrap: balance;
}
</style>
