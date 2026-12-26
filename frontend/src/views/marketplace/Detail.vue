<script setup>
import { DEFAULT_AVATAR } from '@/components/scenery/scenery.js'
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { isTemporaryFailure } from '@/utils/loadError'
import { getMarketplaceItemById } from "../../api/marketplaceEndpoints.js"

import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRoute, useRouter } from 'vue-router'

import CommunityHeader from '../../components/community/CommunityHeader.vue'
import ReportButton from '../../components/community/ReportButton.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AuthAvatar from '@/components/social/AuthAvatar.vue'
import { maskContactHandle, maskPhone } from '@/utils/mask'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const id = route.params.id

const loading = ref(true)
const detail = ref(null)
const loadFailed = ref(false)
const errorMessage = ref('')
const tipVisible = ref(false)
const tipText = ref('')

function showTopTips(text) {
  tipText.value = text
  tipVisible.value = true
  setTimeout(() => {
    tipVisible.value = false
  }, 2000)
}

function copyQQ() {
  const qq = detail.value?.contact?.qq
  if (!qq) return
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(qq).then(() => {
      showTopTips(t('marketplace.detail.qqCopied'))
    }).catch(() => {
      fallbackCopy(qq)
    })
  } else {
    fallbackCopy(qq)
  }
}

function fallbackCopy(text) {
  const ta = document.createElement('textarea')
  ta.value = text
  ta.style.position = 'fixed'
  ta.style.opacity = '0'
  document.body.appendChild(ta)
  ta.select()
  try {
    document.execCommand('copy')
    showTopTips(t('marketplace.detail.qqCopied'))
  } catch (e) {
    showTopTips(t('marketplace.detail.copyFailed'))
  }
  document.body.removeChild(ta)
}

function callPhone() {
  const phone = detail.value?.contact?.phone
  if (phone) window.location.href = `tel:${phone}`
}

function mapMarketplaceDetail(info) {
  const item = info?.item || {}
  const profile = info?.profile || {}
  return {
    images: Array.isArray(item.pictureURL) ? item.pictureURL : [],
    price: item.price,
    title: item.name,
    location: item.location,
    desc: item.description,
    seller: {
      name: profile.displayName || item.displayName || '—',
      authorId: item.authorId || null,
      publishTime: item.publishTime || '',
      avatar: item.authorId
        ? `/api/social/users/${item.authorId}/avatar`
        : (profile.avatarURL || DEFAULT_AVATAR)
    },
    contact: {
      qq: item.qq || '',
      phone: item.phone || ''
    }
  }
}

async function loadDetail() {
  loading.value = true
  loadFailed.value = false
  try {
    const res = await getMarketplaceItemById(id)
    const info = res?.data
    if (info && res.success !== false) {
      detail.value = mapMarketplaceDetail(info)
    } else {
      detail.value = null
      errorMessage.value = res?.message || t('marketplace.detail.itemNotFound')
    }
  } catch (e) {
    detail.value = null
    errorMessage.value = t('marketplace.detail.loadFailed')
    if (isTemporaryFailure(e)) loadFailed.value = true
  } finally {
    loading.value = false
  }
}

onMounted(loadDetail)
</script>

<template>
  <div class="min-h-screen pb-5">
    <!-- 统一顶部导航栏 -->
    <CommunityHeader landmark="qilou" :title="t('marketplace.detail.title')" :showBack="true" @back="router.back()" backTo="">
      <template v-if="detail" #right><ReportButton module="marketplace" :target-id="route.params.id" /></template>
    </CommunityHeader>

    <!-- 加载中 -->
    <div v-if="loading" class="marketplace-detail-state-shell px-4 pt-4">
      <div class="marketplace-detail-state-card">
        <AppLoading :label="t('communityCommon.loading')" class="py-16" />
      </div>
    </div>

    <template v-else-if="detail">
      <article class="listing">
        <div v-if="detail.images?.length" class="listing__photos">
          <img v-for="(img, idx) in detail.images" :key="idx" :src="img" :alt="t('marketplace.detail.imageAlt', { index: idx + 1 })" />
        </div>
        <div class="listing__body">
          <p class="listing__price display-serif tabular-num">¥{{ detail.price }}</p>
          <h2 class="listing__title">{{ detail.title }}</h2>
          <p class="listing__desc">{{ detail.desc || '—' }}</p>
          <dl class="listing__facts">
            <div><dt>{{ t('marketplace.detail.location') }}</dt><dd>{{ detail.location || '—' }}</dd></div>
            <div><dt>{{ t('marketplace.detail.publishTime') }}</dt><dd>{{ detail.seller?.publishTime || '—' }}</dd></div>
            <div>
              <dt>{{ t('marketplace.detail.publisher') }}</dt>
              <dd>
                <component
                  :is="detail.seller?.authorId ? RouterLink : 'span'"
                  :to="detail.seller?.authorId ? `/social/users/${detail.seller.authorId}` : undefined"
                  class="listing__seller"
                >
                  <AuthAvatar class="listing__avatar" :url="detail.seller?.avatar || ''" :alt="t('profile.avatar')" />
                  {{ detail.seller?.name || '—' }}
                </component>
              </dd>
            </div>
            <div><dt>{{ t('marketplace.detail.qq') }}</dt><dd class="tabular-num">{{ detail.contact?.qq ? maskContactHandle(detail.contact.qq) : '—' }}</dd></div>
            <div v-if="detail.contact?.phone">
              <dt>{{ t('marketplace.detail.phone') }}</dt>
              <dd class="tabular-num">
                {{ maskPhone(detail.contact.phone) }}
                <a :href="'sms:' + detail.contact.phone">{{ t('marketplace.detail.sms') }}</a>
              </dd>
            </div>
          </dl>
          <p class="listing__risk">{{ t('marketplace.detail.riskHint') }}</p>
        </div>
      </article>
    </template>

    <div v-else-if="loadFailed" class="marketplace-detail-state-shell px-4 pt-4">
      <AppLoadFailed @retry="loadDetail" />
    </div>
    <!-- Empty State -->
    <div v-else class="marketplace-detail-state-shell px-4 pt-4">
      <div class="marketplace-detail-state-card">
        <AppEmpty
          :category="errorMessage ? 'error' : 'life'"
          :title="t('marketplace.detail.loadFailedOrMissing')"
          :description="errorMessage || t('marketplace.detail.loadFailed')"
          :action-text="t('common.back')"
          action-variant="primary"
          @action="router.back()"
        />
      </div>
    </div>

    <!-- 底部悬浮操作栏 -->
    <div v-if="detail && !loading" class="marketplace-detail-actionbar">
      <button type="button" class="marketplace-detail-copy" @click="copyQQ">{{ t('marketplace.detail.copyQQ') }}</button>
      <button v-if="detail.contact?.phone" type="button" class="marketplace-detail-call" @click="callPhone">{{ t('marketplace.detail.call') }}</button>
    </div>

    <!-- TopTips -->
    <div v-show="tipVisible" class="fixed top-0 left-0 right-0 py-2.5 text-center text-sm z-[6000] transition-opacity duration-300 bg-black/70 text-white">{{ tipText }}</div>
  </div>
</template>

<style scoped>
.listing { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); align-items: start; gap: 44px; padding: 20px 20px 24px; }
.listing__photos { display: grid; gap: 12px; }
.listing__photos img { width: 100%; border-radius: 4px; }
.listing__price { margin: 0; color: var(--c-kapok); font-size: 40px; line-height: 1.2; }
.listing__title { margin: 8px 0 0; color: var(--c-text-1); font-size: 24px; font-weight: 600; line-height: 1.45; }
.listing__desc { margin: 10px 0 24px; color: var(--c-text-1); font-size: 16px; line-height: 1.8; overflow-wrap: anywhere; }
.listing__facts { margin: 0; }
.listing__facts > div { display: grid; grid-template-columns: 104px minmax(0, 1fr); gap: 12px; padding: 12px 0; border-top: 1px solid var(--c-divider); }
.listing__facts dt { color: var(--c-text-2); font-size: 15px; }
.listing__facts dd { margin: 0; color: var(--c-text-1); font-size: 15px; }
.listing__facts dd > a { margin-left: 12px; }
.listing__seller { display: inline-flex; align-items: center; gap: 9px; margin: 0 !important; }
.listing__avatar { display: block; width: 24px; height: 24px; overflow: hidden; border-radius: 50%; }
.listing__risk { margin: 18px 0 0; color: var(--c-text-2); font-size: 14px; text-align: center; }

.marketplace-detail-actionbar { display: flex; justify-content: flex-end; gap: 12px; padding: 0 20px; }

.marketplace-detail-actionbar button {
  min-width: 168px;
  min-height: 48px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-surface);
  color: var(--c-text-1);
  cursor: pointer;
  font-size: 16px;
  font-weight: 600;
}

.marketplace-detail-actionbar .marketplace-detail-call { border-color: transparent; background: var(--c-primary); color: var(--c-on-primary); }
.marketplace-detail-state-shell { max-width: 1180px; margin: 0 auto; }

@media (max-width: 767px) {
  .listing { display: block; padding: 0 0 92px; }
  .listing__photos img { border-radius: 0; }
  .listing__body { padding: 18px 20px 0; }
  .marketplace-detail-actionbar { position: fixed; right: 0; bottom: 0; left: 0; z-index: 400; padding: 10px 16px calc(10px + env(safe-area-inset-bottom, 0px)); background: var(--c-surface); box-shadow: 0 -1px 0 var(--c-divider); }
  .marketplace-detail-actionbar button { min-width: 0; flex: 1; }
}
</style>
