<script setup>
import { computed } from 'vue'
import AppMotif from './AppMotif.vue'
import { isKapokSeason } from './motifs.js'

const props = defineProps({
  now: {
    type: [Date, String, Number],
    default: null,
  },
})

const visible = computed(() => isKapokSeason(props.now))
</script>

<template>
  <div v-if="visible" class="seasonal-accent" aria-hidden="true">
    <AppMotif name="kapok" class="seasonal-accent__motif" />
  </div>
</template>

<style scoped>
.seasonal-accent {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
  user-select: none;
  color: var(--c-kapok);
  opacity: 0.16;
}

[data-theme="dark"] .seasonal-accent {
  opacity: 0.2;
}

.seasonal-accent__motif {
  position: absolute;
  top: -32px;
  right: -32px;
  width: 184px;
  height: 184px;
}
</style>
