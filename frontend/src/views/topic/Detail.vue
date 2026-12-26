<script setup>
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { isTemporaryFailure } from '@/utils/loadError'
import { getTopicById, postTopicByIdLike } from "../../api/topicEndpoints.js"

import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import CommunityHeader from '../../components/community/CommunityHeader.vue'
import ReportButton from '../../components/community/ReportButton.vue'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const topic = ref(null)
const loading = ref(true)
const loadFailed = ref(false)

async function loadDetail() {
  try {
    loading.value = true
    loadFailed.value = false
    const res = await getTopicById(route.params.id)
    const data = res?.data
    if (data && res.success !== false) {
      topic.value = {
        id: data.id,
        topic: data.topic || '',
        content: data.content || '',
        publishTime: data.publishTime || '',
        likeCount: data.likeCount ?? 0,
        liked: data.liked === true,
        authorId: data.authorId || null,
        authorName: data.username || '',
        images: Array.isArray(data.imageUrls) ? data.imageUrls : []
      }
    } else {
      topic.value = null
    }
  } catch (e) {
    topic.value = null
    if (isTemporaryFailure(e)) loadFailed.value = true
  } finally {
    loading.value = false
  }
}

function handleLike() {
  if (!topic.value || topic.value.liked) {
    return
  }
  postTopicByIdLike(topic.value.id).then(() => {
    topic.value.liked = true
    topic.value.likeCount++
  }).catch(() => {})
}

onMounted(async () => {
  await loadDetail()
})
</script>

<template>
  <div class="min-h-screen">
    <CommunityHeader landmark="tower" :title="t('topic.detail.title')" @back="router.back()" backTo="">
      <template v-if="topic" #right><ReportButton module="topic" :target-id="route.params.id" /></template>
    </CommunityHeader>

    <AppLoading v-if="loading" :label="t('common.loading')" class="py-4" />

    <div v-else-if="topic" class="p-4">
      <div class="ui-panel bg-[var(--c-surface)] rounded-xl p-4 shadow-sm">
        <div class="flex items-center justify-between gap-3">
          <span class="text-[var(--c-primary)] text-base font-semibold">#{{ topic.topic || t('topic.detail.defaultTopic') }}</span>
          <span class="text-[var(--c-text-3)] text-xs shrink-0">{{ topic.publishTime || t('common.recentUpdate') }}</span>
        </div>
        <button
          v-if="topic.authorId"
          type="button"
          class="mt-2 text-sm text-[var(--c-primary)] bg-transparent border-0 p-0 cursor-pointer"
          @click="router.push(`/social/users/${topic.authorId}`)"
        >{{ topic.authorName || t('social.viewAuthor') }}</button>
        <p class="mt-4 text-sm leading-[1.7] text-[var(--c-text-1)] whitespace-pre-wrap">{{ topic.content || t('topic.detail.emptyContent') }}</p>
        <div v-if="topic.images.length" class="mt-4 grid grid-cols-2 gap-2.5">
          <img
            v-for="(image, index) in topic.images"
            :key="`${topic.id}-${index}`"
            :src="image"
            :alt="t('topic.imageAlt', { index: index + 1 })"
            class="w-full rounded-lg object-cover bg-[var(--c-bg)]"
          >
        </div>
        <div class="mt-4 flex justify-end">
          <button
            type="button"
            class="border-none rounded-lg px-3.5 py-2 text-sm cursor-pointer transition-all duration-200"
            :class="topic.liked ? 'text-[var(--c-text-3)] bg-[var(--c-bg)]' : 'text-[var(--c-primary)] bg-[color-mix(in_srgb,var(--c-primary)_10%,var(--c-surface))]'"
            @click="handleLike"
          >
            {{ topic.liked ? t('topic.detail.liked') : t('topic.detail.like') }} {{ topic.likeCount || 0 }}
          </button>
        </div>
      </div>
    </div>

    <AppLoadFailed v-else-if="loadFailed" class="mt-4" @retry="loadDetail" />
    <AppEmpty v-else category="no-results" class="mt-4" :title="t('topic.detail.notFound')" />
  </div>
</template>
