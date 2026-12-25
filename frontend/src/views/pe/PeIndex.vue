<script setup>
import AppEmpty from '@/components/ui/AppEmpty.vue'
import PageBar from '@/components/ui/PageBar.vue'
import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'

const { t } = useI18n()

const isWechat = ref(true) // 默认设为 true 避免渲染闪烁

const PE_EXTERNAL_URL = import.meta.env.VITE_PE_EXTERNAL_URL
  ?? 'https://open.weixin.qq.com/connect/oauth2/authorize?appid=wxa2d196aa4b8a7600&redirect_uri=http%3A%2F%2F5itsn.com%2FWeixin%2FOAuth2%2FUserInfoCallback&response_type=code&scope=snsapi_userinfo&state=TestUrlTestResult&connect_redirect=1#wechat_redirect'

onMounted(() => {
  const ua = navigator.userAgent.toLowerCase()
  if (/micromessenger/.test(ua)) {
    window.location.replace(PE_EXTERNAL_URL)
  } else {
    isWechat.value = false
  }
})
</script>

<template>
  <div v-if="!isWechat" class="subpage min-h-screen bg-[var(--c-bg)]">
    <!-- Sticky header -->
    <PageBar :title="t('feature.pe.name')" landmark="lion" @back="$router.back()" />

    <div class="subpage-body max-w-lg mx-auto px-4 py-6">
      <AppEmpty category="no-results" :title="t('pePage.wechatRequiredTitle')" :description="t('pePage.wechatRequiredDescription')" />
    </div>
  </div>
</template>
