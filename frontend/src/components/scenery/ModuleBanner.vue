<script setup>
import { computed } from 'vue'
import { useThemeMode } from '@/composables/useThemeMode'
import { MODULE_BANNERS, sceneryUrl } from './scenery.js'

const props = defineProps({
  name: { type: String, required: true, validator: (value) => value in MODULE_BANNERS },
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  titleId: { type: String, default: undefined }
})

const isDark = useThemeMode()
const banner = computed(() => MODULE_BANNERS[props.name])
const landmarkUrl = computed(() => sceneryUrl(`${banner.value.landmark}-${isDark.value ? 'night' : 'day'}`))
</script>

<!-- One landmark on a misty horizon. The sky fades into the page and the ground line carries on into the tabs. -->
<template>
  <section class="module-banner" :class="`module-banner--${banner.landmark}`" :style="{ '--tint': banner.tint }">
    <svg class="module-banner__hills" viewBox="0 0 1000 150" preserveAspectRatio="none" aria-hidden="true">
      <path class="module-banner__hill-far" d="M0 150C120 96 250 60 390 78S640 40 760 26S930 52 1000 34V150Z" />
      <path class="module-banner__hill-near" d="M120 150C260 112 420 104 560 116S820 78 1000 96V150Z" />
    </svg>
    <div class="module-banner__inner">
      <img class="module-banner__landmark" :src="landmarkUrl" alt="" aria-hidden="true" />
      <slot name="nav" />
      <div class="module-banner__text">
        <h1 :id="titleId" class="module-banner__title display-serif">{{ title }}</h1>
        <p v-if="subtitle" class="module-banner__subtitle">{{ subtitle }}</p>
      </div>
    </div>
  </section>
</template>

<style scoped>
.module-banner {
  --sky: color-mix(in srgb, var(--tint) 58%, var(--c-bg));
  position: relative;
  overflow: hidden;
  border-bottom: 1px solid var(--c-border);
  background: linear-gradient(var(--sky), var(--c-bg) 92%);
  color: var(--c-text-1);
}

[data-theme="dark"] .module-banner { --sky: color-mix(in srgb, var(--tint) 11%, var(--c-bg)); }

.module-banner__hills {
  position: absolute;
  right: 0;
  bottom: 0;
  width: 68%;
  height: 74%;
  -webkit-mask: linear-gradient(90deg, #0000, #000 55%);
  mask: linear-gradient(90deg, #0000, #000 55%);
}

.module-banner__hill-far { fill: color-mix(in srgb, var(--tint) 62%, var(--c-bg)); }
.module-banner__hill-near { fill: color-mix(in srgb, var(--tint) 88%, var(--c-bg)); }
[data-theme="dark"] .module-banner__hill-far { fill: color-mix(in srgb, var(--tint) 12%, var(--c-bg)); }
[data-theme="dark"] .module-banner__hill-near { fill: color-mix(in srgb, var(--tint) 19%, var(--c-bg)); }

.module-banner__inner {
  position: relative;
  display: flex;
  min-height: 196px;
  max-width: 1200px;
  flex-direction: column;
  justify-content: center;
  margin: 0 auto;
  padding: 24px 40px;
}

.module-banner__landmark {
  position: absolute;
  right: 72px;
  bottom: 0;
  width: auto;
  height: 150px;
}

.module-banner--tower .module-banner__landmark { right: 128px; height: 182px; }
.module-banner--diaolou .module-banner__landmark { right: 104px; height: 168px; }
.module-banner--qilou .module-banner__landmark { height: 132px; }
.module-banner--chenjiaci .module-banner__landmark { height: 138px; }
.module-banner--frangipani .module-banner__landmark { bottom: -18px; height: 164px; }

.module-banner__text { max-width: 58%; }

.module-banner__title {
  margin: 0;
  font-size: clamp(34px, 3.6vw, 46px);
  line-height: 1.25;
  overflow-wrap: anywhere;
}

.module-banner__subtitle {
  margin: 6px 0 0;
  color: var(--c-text-2);
  font-size: 15px;
  line-height: 1.6;
}

@media (max-width: 767px) {
  .module-banner__hills { width: 88%; height: 58%; }

  .module-banner__inner {
    min-height: 186px;
    justify-content: flex-start;
    padding: 4px 20px 20px;
  }

  .module-banner__text { max-width: 60%; }
  .module-banner__title { font-size: 32px; }
  .module-banner__subtitle { margin-top: 2px; font-size: 14px; }
  .module-banner__landmark { right: 18px; height: 108px; }
  .module-banner--tower .module-banner__landmark { right: 46px; height: 142px; }
  .module-banner--diaolou .module-banner__landmark { right: 34px; height: 128px; }
  .module-banner--qilou .module-banner__landmark { height: 88px; }
  .module-banner--chenjiaci .module-banner__landmark { height: 98px; }
  .module-banner--frangipani .module-banner__landmark { bottom: -12px; height: 120px; }
}
</style>
