<script setup>
import { computed } from 'vue'
import { MOTIF_NAMES, MOTIF_SOURCES } from './motifs.js'

const props = defineProps({
  name: {
    type: String,
    required: true,
    validator: (value) => MOTIF_NAMES.includes(value),
  },
})

const svgSource = computed(() => MOTIF_SOURCES[props.name] || '')
</script>

<template>
  <span
    v-if="svgSource"
    class="app-motif"
    :data-motif="props.name"
    aria-hidden="true"
    v-html="svgSource"
  />
</template>

<style scoped>
.app-motif {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  line-height: 0;
  fill: currentColor;
}

.app-motif :deep(> svg) {
  display: block;
  width: 100%;
  height: 100%;
  fill: currentColor;
}
</style>
