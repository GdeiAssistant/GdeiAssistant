<script setup>
import { computed } from 'vue'
import { useThemeMode } from '@/composables/useThemeMode'
import { sceneryUrl } from '@/components/scenery/scenery.js'
import { isKapokSeason } from './motifs.js'

const props = defineProps({
  now: {
    type: [Date, String, Number],
    default: null,
  },
})

const isDark = useThemeMode()
const visible = computed(() => isKapokSeason(props.now))
const url = computed(() => sceneryUrl(isDark.value ? 'kapok-night' : 'kapok-day'))
</script>

<template>
  <img v-if="visible" class="seasonal-accent" data-motif="kapok" :src="url" alt="" aria-hidden="true" />
</template>

<style scoped>
.seasonal-accent {
  position: absolute;
  top: 56px;
  right: -46px;
  width: 210px;
  max-width: none;
  pointer-events: none;
  transform: rotate(10deg);
  user-select: none;
}

@media (min-width: 1500px) {
  .seasonal-accent { top: -40px; width: 300px; }
}

@media (max-width: 767px) {
  .seasonal-accent { top: 58px; right: -34px; width: 116px; }
}
</style>
