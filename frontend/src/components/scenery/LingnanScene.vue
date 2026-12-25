<script setup>
import { computed, useId } from 'vue'
import { useThemeMode } from '@/composables/useThemeMode'
import { sceneryUrl } from './scenery.js'

const props = defineProps({
  /** auto follows the theme: day in light mode, night in dark mode */
  time: {
    type: String,
    default: 'auto',
    validator: (value) => ['auto', 'day', 'dusk', 'night'].includes(value)
  },
  /** Lets the water fade into the page below the scenery */
  fade: { type: Boolean, default: false }
})

const isDark = useThemeMode()
const palette = computed(() => {
  if (props.time !== 'auto') return props.time
  return isDark.value ? 'night' : 'day'
})
const townStyle = computed(() => ({
  backgroundImage: `url("${sceneryUrl(`chenjiaci-${palette.value}`)}"), url("${sceneryUrl(`street-${palette.value}`)}")`
}))
const towerUrl = computed(() => sceneryUrl(palette.value === 'night' ? 'tower-night' : `tower-far-${palette.value}`))
const ramsUrl = computed(() => sceneryUrl(`rams-far-${palette.value}`))

const rippleId = `ripples-${useId()}`
const RIPPLE_ROWS = [
  [8, 20, 118], [8, 214, 74], [21, 96, 92], [21, 262, 60], [35, 8, 70], [35, 150, 128], [50, 72, 104], [50, 236, 88]
]
</script>

<template>
  <div class="lingnan-scene" :class="[`lingnan-scene--${palette}`, { 'lingnan-scene--fade': fade }]" :data-time="palette" aria-hidden="true">
    <span class="lingnan-scene__sun"></span>
    <svg class="lingnan-scene__hills" viewBox="0 0 1440 200" preserveAspectRatio="none">
      <path class="lingnan-scene__hill-far" d="M0 120C170 20 330 10 500 90S870 130 1040 74S1330 40 1440 92V200H0Z" />
      <path class="lingnan-scene__hill-near" d="M0 160C150 120 360 170 580 146S1010 108 1440 150V200H0Z" />
    </svg>
    <img class="lingnan-scene__rams" :src="ramsUrl" alt="" />
    <img class="lingnan-scene__tower" :src="towerUrl" alt="" />
    <div class="lingnan-scene__town" :style="townStyle"></div>
    <div class="lingnan-scene__water">
      <div class="lingnan-scene__reflection" :style="townStyle"></div>
      <svg class="lingnan-scene__ripples" width="100%" height="100%">
        <defs>
          <pattern :id="rippleId" width="340" height="60" patternUnits="userSpaceOnUse">
            <path v-for="[y, x, length] in RIPPLE_ROWS" :key="`${y}-${x}`" :d="`M${x} ${y}h${length}`" />
          </pattern>
        </defs>
        <rect width="100%" height="100%" :fill="`url(#${rippleId})`" />
      </svg>
    </div>
  </div>
</template>

<style scoped>
.lingnan-scene {
  --street-height: clamp(84px, 12.2vw, 190px);
  --temple-height: calc(var(--street-height) * 1.17);
  --water-height: clamp(44px, 5vw, 76px);
  --temple-x: 48%;
  --rams-x: 14%;
  --tower-x: 93%;
  --sun-x: 57%;
  --sun-y: 22%;
  --sun-size: clamp(52px, 10vw, 150px);
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
  user-select: none;
  background: linear-gradient(var(--sky-top), var(--sky-middle) 55%, var(--sky-low));
}

.lingnan-scene--day {
  --sky-top: #BFDCDD;
  --sky-middle: #DCEAE4;
  --sky-low: #FBE3CD;
  --sun: #FFF6E4;
  --hill-far: #BCD6D3;
  --hill-near: #A3C6C3;
  --water: #A9CDCC;
  --ripple: #D3E7E3;
}

.lingnan-scene--dusk {
  --sky-top: #33566F;
  --sky-middle: #B97E7C;
  --sky-low: #F8C48B;
  --sun: #FFE3AE;
  --hill-far: #8D7683;
  --hill-near: #6E6A80;
  --water: #6E7F92;
  --ripple: #E8B48F;
}

.lingnan-scene--night {
  --sky-top: #0B1A28;
  --sky-middle: #15303F;
  --sky-low: #2B4C5A;
  --sun: #F3E8C8;
  --hill-far: #1B3A48;
  --hill-near: #16303D;
  --water: #122A39;
  --ripple: #2C5262;
}

.lingnan-scene__sun {
  position: absolute;
  top: var(--sun-y);
  left: var(--sun-x);
  width: var(--sun-size);
  height: var(--sun-size);
  border-radius: 50%;
  background: var(--sun);
}

.lingnan-scene__hills {
  position: absolute;
  bottom: var(--water-height);
  left: 0;
  width: 100%;
  height: calc(var(--street-height) * 1.36);
}

.lingnan-scene__hill-far { fill: var(--hill-far); }
.lingnan-scene__hill-near { fill: var(--hill-near); }

.lingnan-scene__rams,
.lingnan-scene__tower {
  position: absolute;
  width: auto;
  max-width: none;
}

.lingnan-scene__rams {
  bottom: calc(var(--water-height) + var(--street-height) * 0.93);
  left: var(--rams-x);
  height: calc(var(--street-height) * 0.8);
}

.lingnan-scene__tower {
  bottom: var(--water-height);
  left: var(--tower-x);
  height: calc(var(--street-height) * 2.3);
  transform: translateX(-50%);
}

.lingnan-scene__town,
.lingnan-scene__reflection {
  position: absolute;
  right: 0;
  left: 0;
  background-position: var(--temple-x) 100%, 0 100%;
  background-repeat: no-repeat, repeat-x;
  background-size: auto var(--temple-height), auto var(--street-height);
}

.lingnan-scene__town {
  bottom: var(--water-height);
  height: var(--temple-height);
}

.lingnan-scene__water {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: var(--water-height);
  overflow: hidden;
  background: var(--water);
}

.lingnan-scene--fade .lingnan-scene__water::after {
  position: absolute;
  inset: 0;
  background: linear-gradient(color-mix(in srgb, var(--c-bg) 0%, transparent) 20%, var(--c-bg));
  content: '';
}

.lingnan-scene__reflection {
  top: 0;
  height: 100%;
  opacity: 0.4;
  transform: scaleY(-1);
}

.lingnan-scene__ripples {
  position: absolute;
  inset: 0;
}

.lingnan-scene__ripples path {
  fill: none;
  stroke: var(--ripple);
  stroke-linecap: round;
  stroke-width: 2.6;
  opacity: 0.75;
}

@media (max-width: 767px) {
  .lingnan-scene {
    --temple-x: 42%;
    --rams-x: 1%;
    --tower-x: 88%;
    --sun-x: 66%;
    --sun-y: 30%;
  }
}
</style>
