<script setup>
import { DEFAULT_AVATAR } from '@/components/scenery/scenery.js'
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { isTemporaryFailure } from '@/utils/loadError'
import { getLostFoundItemById } from "../../api/lostandfoundEndpoints.js"

import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import CommunityHeader from '../../components/community/CommunityHeader.vue'
import ReportButton from '../../components/community/ReportButton.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AuthAvatar from '@/components/social/AuthAvatar.vue'
import { maskContactHandle, maskPhone } from '@/utils/mask'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const id = route.params.id
const detail = ref(null)
const loading = ref(true)
const loadFailed = ref(false)
const errorMessage = ref('')

function mapDetail(info) {
  const item = info?.item || {}
  const profile = info?.profile || {}
  return {
    title: item.name,
    desc: item.description,
    location: item.location,
    type: item.lostType,
    time: item.publishTime || '',
    images: Array.isArray(item.pictureURL) ? item.pictureURL : [],
    seller: {
      name: profile.nickname || profile.username || t('topic.anonymousUser'),
      avatar: profile.avatarURL || DEFAULT_AVATAR,
      authorId: item.authorId || null
    },
    contact: {
      qq: item.qq || '',
      wechat: item.wechat || '',
      phone: item.phone || ''
    }
  }
}

async function loadDetail() {
  loading.value = true
  loadFailed.value = false
  try {
    const res = await getLostFoundItemById(id)
    const info = res?.data
    if (info && res.success !== false) {
      detail.value = mapDetail(info)
    } else {
      detail.value = null
      errorMessage.value = t('common.noData')
    }
  } catch (e) {
    detail.value = null
    errorMessage.value = t('communityCommon.loadFailed')
    if (isTemporaryFailure(e)) loadFailed.value = true
  } finally {
    loading.value = false
  }
}

onMounted(loadDetail)

function copyText(text) {
  if (navigator.clipboard) {
    navigator.clipboard.writeText(text).then(() => {
      // 可以显示提示
    })
  } else {
    const textarea = document.createElement('textarea')
    textarea.value = text
    document.body.appendChild(textarea)
    textarea.select()
    document.execCommand('copy')
    document.body.removeChild(textarea)
  }
}
</script>

<template>
  <div class="community-lostandfound-page min-h-screen">
    <!-- 统一顶部导航栏 -->
    <CommunityHeader landmark="diaolou" :title="t('lostandfound.detail.title')" @back="router.back()" backTo="">
      <template v-if="detail" #right><ReportButton module="lostandfound" :target-id="route.params.id" /></template>
    </CommunityHeader>

    <!-- Loading -->
    <div v-if="loading" class="community-lostandfound-detail-state-shell px-4 pt-4">
      <div class="community-lostandfound-detail-state-card">
        <AppLoading :label="t('communityCommon.loading')" class="py-16" />
      </div>
    </div>

    <template v-else-if="detail">
      <!-- 图片轮播 -->
      <div v-if="detail.images && detail.images.length > 0" class="w-full bg-[var(--c-surface)] overflow-x-auto overflow-y-hidden">
        <div class="flex">
          <img
            v-for="(img, index) in detail.images"
            :key="index"
            :src="img"
            :alt="t('lostandfound.detail.imageAlt', { index: index + 1 })"
            class="w-full max-h-[420px] shrink-0 object-contain block"
          />
        </div>
      </div>

      <!-- 基本信息 -->
      <div class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm transition-transform p-4 border-b border-[var(--c-border)] rounded-none m-0">
        <h5 class="text-lg font-medium text-[var(--c-text-1)] m-0 mb-2.5 p-0">{{ detail.title }}</h5>
        <p class="text-callout text-[var(--c-text-3)] m-0 p-0">{{ t('lostandfound.detail.publishTime') }}<b>{{ detail.time }}</b></p>
      </div>

      <!-- 地点信息 -->
      <p class="bg-[var(--c-surface)] p-4 border-b border-[var(--c-border)] text-sm text-[var(--c-text-2)] m-0 flex items-center rounded-none">
        <span class="flex shrink-0 items-center">
          <i class="community-lostandfound-detail-icon community-lostandfound-detail-icon--location inline-block w-5 h-5 mr-[14px]"></i>
          {{ detail.type === 0 ? t('lostandfound.detail.lostLocation') : t('lostandfound.detail.foundLocation') }}
        </span>
        {{ detail.location }}
      </p>

      <!-- 发布者信息 -->
      <div class="bg-[var(--c-surface)] p-4 border-b border-[var(--c-border)] rounded-none">
        <a
          class="flex items-center gap-2.5 no-underline"
          :class="detail.seller?.authorId ? 'text-[var(--c-primary)]' : 'text-[var(--c-text-1)]'"
          href="javascript:;"
          @click="detail.seller?.authorId && router.push(`/social/users/${detail.seller.authorId}`)"
        >
          <i class="w-10 h-10 rounded-full overflow-hidden block shrink-0">
            <AuthAvatar :url="detail.seller?.avatar" :alt="t('profile.avatar')" img-class="w-full h-full" />
          </i>
          <span class="text-sm text-[var(--c-text-1)]">{{ t('lostandfound.detail.publisher') }}{{ detail.seller?.name || t('topic.anonymousUser') }}</span>
        </a>
      </div>

      <!-- 物品描述 -->
      <div class="bg-[var(--c-surface)] relative p-4 pl-[50px] border-b border-[var(--c-border)] text-sm text-[var(--c-text-2)] min-h-[50px] flex items-center rounded-none">
        <i class="community-lostandfound-detail-icon community-lostandfound-detail-icon--info absolute left-4 top-1/2 -translate-y-1/2 w-5 h-5"></i>
        <p class="m-0 p-0 leading-relaxed">{{ t('lostandfound.detail.description') }}{{ detail.desc }}</p>
      </div>

      <!-- 联系方式 -->
      <div class="bg-[var(--c-surface)] relative p-4 pl-[50px] text-sm text-[var(--c-text-2)] min-h-[50px] rounded-none">
        <i class="community-lostandfound-detail-icon community-lostandfound-detail-icon--contact absolute left-4 top-4 w-5 h-5"></i>
        <span class="block mb-2.5">{{ t('lostandfound.detail.contact') }}</span>
        <div v-if="detail.contact?.qq" class="flex items-center justify-between py-2 border-b border-[var(--c-border)]">
          <span>{{ t('lostandfound.detail.qq') }}<b>{{ maskContactHandle(detail.contact.qq) }}</b></span>
          <button class="community-lostandfound-contact-action inline-flex min-h-10 items-center px-3 text-callout bg-transparent border rounded-md cursor-pointer no-underline" @click="copyText(detail.contact.qq)">{{ t('lostandfound.detail.copyQQ') }}</button>
        </div>
        <div v-if="detail.contact?.wechat" class="flex items-center justify-between py-2 border-b border-[var(--c-border)]">
          <span>{{ t('lostandfound.detail.wechat') }}<b>{{ maskContactHandle(detail.contact.wechat) }}</b></span>
          <button class="community-lostandfound-contact-action inline-flex min-h-10 items-center px-3 text-callout bg-transparent border rounded-md cursor-pointer no-underline" @click="copyText(detail.contact.wechat)">{{ t('lostandfound.detail.copyWechat') }}</button>
        </div>
        <div v-if="detail.contact?.phone" class="flex items-center justify-between py-2">
          <span>{{ t('lostandfound.detail.phone') }}<a class="text-[var(--c-text-2)]">{{ maskPhone(detail.contact.phone) }}</a></span>
          <span class="flex gap-2">
            <a :href="`tel:${detail.contact.phone}`" class="community-lostandfound-contact-action inline-flex min-h-10 items-center px-3 text-callout bg-transparent border rounded-md cursor-pointer no-underline">{{ t('lostandfound.detail.call') }}</a>
            <a :href="`sms:${detail.contact.phone}`" class="community-lostandfound-contact-action inline-flex min-h-10 items-center px-3 text-callout bg-transparent border rounded-md cursor-pointer no-underline">{{ t('lostandfound.detail.sms') }}</a>
          </span>
        </div>
      </div>
    </template>

    <div v-else-if="loadFailed" class="community-lostandfound-detail-state-shell px-4 pt-4 pb-6">
      <AppLoadFailed @retry="loadDetail" />
    </div>
    <div v-else class="community-lostandfound-detail-state-shell px-4 pt-4 pb-6">
      <div class="community-lostandfound-detail-state-card">
        <AppEmpty
          :category="errorMessage ? 'error' : 'life'"
          :title="t('common.noData')"
          :description="errorMessage || t('communityCommon.loadFailed')"
          :action-text="t('common.back')"
          action-variant="primary"
          @action="router.back()"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.community-lostandfound-detail-state-shell {
  max-width: 1180px;
  margin: 0 auto;
}

.community-lostandfound-detail-state-card {
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-surface);
  box-shadow: none;
}

.community-lostandfound-detail-icon {
  display: block;
  background-color: color-mix(in srgb, var(--c-primary) 82%, var(--c-text-1));
  mask-repeat: no-repeat;
  mask-position: center;
  mask-size: contain;
  -webkit-mask-repeat: no-repeat;
  -webkit-mask-position: center;
  -webkit-mask-size: contain;
}

.community-lostandfound-detail-icon--location {
  mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 384 512'%3E%3Cpath d='M192 0C86 0 0 86 0 192c0 77.4 27 99 172.3 309.7a24 24 0 0 0 39.4 0C357 291 384 269.4 384 192 384 86 298 0 192 0zm0 272a80 80 0 1 1 0-160 80 80 0 0 1 0 160z'/%3E%3C/svg%3E");
  -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 384 512'%3E%3Cpath d='M192 0C86 0 0 86 0 192c0 77.4 27 99 172.3 309.7a24 24 0 0 0 39.4 0C357 291 384 269.4 384 192 384 86 298 0 192 0zm0 272a80 80 0 1 1 0-160 80 80 0 0 1 0 160z'/%3E%3C/svg%3E");
}

.community-lostandfound-detail-icon--info {
  mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 512 512'%3E%3Cpath d='M256 8C119 8 8 119 8 256s111 248 248 248 248-111 248-248S393 8 256 8zm0 110a42 42 0 1 1 0 84 42 42 0 0 1 0-84zm56 254c0 7-5 12-12 12h-88c-7 0-12-5-12-12v-24c0-7 5-12 12-12h12v-64h-12c-7 0-12-5-12-12v-24c0-7 5-12 12-12h64c7 0 12 5 12 12v100h12c7 0 12 5 12 12v24z'/%3E%3C/svg%3E");
  -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 512 512'%3E%3Cpath d='M256 8C119 8 8 119 8 256s111 248 248 248 248-111 248-248S393 8 256 8zm0 110a42 42 0 1 1 0 84 42 42 0 0 1 0-84zm56 254c0 7-5 12-12 12h-88c-7 0-12-5-12-12v-24c0-7 5-12 12-12h12v-64h-12c-7 0-12-5-12-12v-24c0-7 5-12 12-12h64c7 0 12 5 12 12v100h12c7 0 12 5 12 12v24z'/%3E%3C/svg%3E");
}

.community-lostandfound-detail-icon--contact {
  mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 512 512'%3E%3Cpath d='M497 361.8l-112-48a24 24 0 0 0-28 6.9l-49.6 60.6A370.7 370.7 0 0 1 131.6 205l60.6-49.6a24 24 0 0 0 6.9-28l-48-112A24.2 24.2 0 0 0 123.4.3L11.4 24.3A24 24 0 0 0 0 48c0 256.5 207.9 464 464 464a24 24 0 0 0 23.7-11.4l24-112a24.2 24.2 0 0 0-14.7-27.6z'/%3E%3C/svg%3E");
  -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 512 512'%3E%3Cpath d='M497 361.8l-112-48a24 24 0 0 0-28 6.9l-49.6 60.6A370.7 370.7 0 0 1 131.6 205l60.6-49.6a24 24 0 0 0 6.9-28l-48-112A24.2 24.2 0 0 0 123.4.3L11.4 24.3A24 24 0 0 0 0 48c0 256.5 207.9 464 464 464a24 24 0 0 0 23.7-11.4l24-112a24.2 24.2 0 0 0-14.7-27.6z'/%3E%3C/svg%3E");
}

.community-lostandfound-contact-action {
  border-color: var(--c-primary);
  color: var(--c-primary);
  transition: background 0.18s ease, border-color 0.18s ease, color 0.18s ease;
}

.community-lostandfound-contact-action:hover {
  background: color-mix(in srgb, var(--c-primary) 8%, transparent);
}
</style>
