<script setup>
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
defineProps({
  week: { type: Number, required: true },
  total: { type: Number, default: 20 }
})
</script>

<!-- Where this week stands in the term. -->
<template>
  <div class="week-ruler" role="img" :aria-label="t('home.weekOfTotal', { week, total })">
    <span
      v-for="tick in total"
      :key="tick"
      class="week-ruler__tick"
      :class="{ 'week-ruler__tick--past': tick < week, 'week-ruler__tick--current': tick === week }"
    ></span>
  </div>
</template>

<style scoped>
.week-ruler {
  display: grid;
  width: 288px;
  max-width: 100%;
  grid-template-columns: repeat(20, 1fr);
  gap: 3px;
}

.week-ruler__tick { height: 7px; background: color-mix(in srgb, var(--c-text-1) 16%, transparent); }
.week-ruler__tick--past { background: color-mix(in srgb, var(--c-primary) 62%, transparent); }
.week-ruler__tick--current { background: var(--c-kapok); }

@media (max-width: 767px) {
  .week-ruler { width: 176px; gap: 2px; }
  .week-ruler__tick { height: 5px; }
}
</style>
