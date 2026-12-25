<script setup>
import { useI18n } from 'vue-i18n'
import AppButton from '@/components/ui/AppButton.vue'
import LingnanScene from './LingnanScene.vue'

defineEmits(['enter'])
const { t } = useI18n()
</script>

<template>
  <section class="about-hero">
    <LingnanScene class="about-hero__scene" fade />
    <div class="about-hero__copy">
      <h1 class="display-serif">{{ t('loginPage.heroTitle') }}</h1>
      <p>{{ t('loginPage.heroSubtitle') }}</p>
      <AppButton class="about-hero__enter" @click="$emit('enter')">{{ t('about.enterSystem') }}</AppButton>
    </div>
  </section>
</template>

<style scoped>
.about-hero { position: relative; height: clamp(450px, 46vw, 600px); overflow: hidden; }
.about-hero__scene { --rams-x: 38%; --sun-x: 54%; }
.about-hero__copy { position: relative; width: min(1120px, calc(100% - 40px)); margin: 0 auto; padding-top: clamp(28px, 3.6vw, 52px); }
.about-hero__copy h1 { margin: 0; font-size: clamp(36px, 4.4vw, 60px); line-height: 1.25; white-space: pre-line; }
.about-hero__copy p { max-width: 26em; margin: 10px 0 0; font-size: 17px; line-height: 1.6; }
.about-hero__enter { margin-top: 16px; }

@media (max-width: 860px) {
  .about-hero__scene { --rams-x: 0%; --sun-x: 68%; --sun-y: 40%; }
}
</style>
