<script setup>
import { getTopicPage, postTopicByIdLike } from "../../api/topicEndpoints.js"

import { Heart } from 'lucide-vue-next'
import { ref, onMounted, onUnmounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import CommunityHeader from '../../components/community/CommunityHeader.vue'
import { createCommunityPullMessages } from '../community/communityContent'

const router = useRouter()
const { t } = useI18n()
const scrollContainer = ref({ get scrollTop() { return window.pageYOffset || document.documentElement.scrollTop } })
const previewImage = ref('')
const previewVisible = ref(false)
const pullMessages = computed(() => createCommunityPullMessages(t))

const PAGE_SIZE = 10
const fetchTopicData = async (page) => {
  const start = (page - 1) * PAGE_SIZE
  const res = await getTopicPage(start, PAGE_SIZE)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map((topicItem) => ({
    id: topicItem.id,
    topicTag: topicItem.topic,
    content: topicItem.content,
    userName: topicItem.username || t('topic.anonymousUser'),
    userAvatar: '/img/avatar/default.png',
    time: topicItem.publishTime,
    images: topicItem.firstImageUrl ? [topicItem.firstImageUrl] : [],
    likeCount: topicItem.likeCount ?? 0,
    isLiked: topicItem.liked === true
  })) : []
  return { list, hasMore: list.length >= PAGE_SIZE }
}

const { items: list, error, retry, loading, finished, refreshing, pullY, loadData, handleTouchStart, handleTouchMove, handleTouchEnd } = useScrollLoad(fetchTopicData)

function handleLike(item) {
  if (item.isLiked) return
  postTopicByIdLike(item.id).then(() => {
    item.isLiked = true
    item.likeCount++
  })
}

function openImagePreview(url) {
  previewImage.value = url
  previewVisible.value = true
}

function closeImagePreview() {
  previewVisible.value = false
  previewImage.value = ''
}

function getImageGridCols(count) {
  if (count === 1) return 'grid-cols-1'
  if (count === 2) return 'grid-cols-2'
  return 'grid-cols-3'
}

function onWindowScroll() {
  if (refreshing.value || loading.value || finished.value) return
  const scrollTop = window.pageYOffset || document.documentElement.scrollTop
  const winH = window.innerHeight
  const docH = document.documentElement.scrollHeight
  if (scrollTop + winH >= docH - 80) loadData()
}

onMounted(() => {
  loadData()
  window.addEventListener('scroll', onWindowScroll)
})
onUnmounted(() => {
  window.removeEventListener('scroll', onWindowScroll)
})
</script>

<template>
  <div
    class="paper-canvas bg-[var(--c-bg)] min-h-screen pb-16"
    @touchstart="handleTouchStart"
    @touchmove="handleTouchMove($event, scrollContainer)"
    @touchend="handleTouchEnd"
  >
    <CommunityHeader :title="t('topic.title')" moduleColor="var(--c-topic)" />

    <div class="flex items-center justify-center overflow-hidden text-xs text-[var(--c-text-3)]" :style="{ height: pullY + 'px' }">
      <span v-if="refreshing" class="flex items-center gap-2"><i class="w-5 h-5 border-2 border-[var(--c-border)] border-t-[var(--c-topic)] rounded-full animate-spin"></i> {{ pullMessages.refreshing }}</span>
      <span v-else-if="pullY > 50">{{ pullMessages.releaseToRefresh }}</span>
      <span v-else-if="pullY > 0">{{ pullMessages.pullToRefresh }}</span>
    </div>

    <div class="p-4 flex flex-col gap-4">
      <div
        v-for="(item, index) in list"
        :key="item.id"
        class="ui-panel bg-[var(--c-surface)] rounded-[var(--radius-card)] border border-[var(--c-border)] p-4 animate-[community-slide-up_0.3s_ease_both]"
        :style="{ animationDelay: (index * 0.05) + 's' }"
      >
        <!-- 卡片头部 -->
        <div class="flex items-center mb-3">
          <img :src="item.userAvatar || '/img/avatar/default.png'" class="w-10 h-10 rounded-full object-cover mr-3" />
          <div class="flex-1">
            <div class="text-sm font-semibold text-[var(--c-text-1)] mb-1">{{ item.userName }}</div>
            <div class="text-xs text-[var(--c-text-3)]">{{ item.time }}</div>
          </div>
        </div>

        <!-- 卡片内容 -->
        <div class="mb-3 leading-relaxed text-sm text-[var(--c-text-1)]">
          <span class="text-[var(--c-topic)] text-base font-medium mr-1.5">{{ item.topicTag }}</span>
          <span class="text-[var(--c-text-1)]">{{ item.content }}</span>
        </div>

        <!-- 图片网格 -->
        <div v-if="item.images && item.images.length > 0" class="mb-3 grid gap-1.5" :class="[getImageGridCols(item.images.length)]">
          <div
            v-for="(img, idx) in item.images"
            :key="idx"
            class="relative rounded-md overflow-hidden cursor-pointer bg-[var(--c-fill-2)]"
            :class="item.images.length === 1 ? 'max-w-[80%] mx-auto' : 'aspect-square'"
          >
            <img
              :src="img"
              :alt="t('topic.imageAlt', { index: idx + 1 })"
              :class="item.images.length === 1 ? 'w-full h-auto max-h-[400px] object-contain' : 'w-full h-full object-cover'"
              @click="openImagePreview(img)"
            />
          </div>
        </div>

        <!-- 互动区 -->
        <div class="flex justify-end pt-2 border-t border-[var(--c-border)]">
          <button
            type="button"
            class="flex items-center gap-1 bg-none border-none text-sm cursor-pointer px-2 py-1 rounded transition-all duration-200"
            :class="item.isLiked ? 'text-[var(--c-topic)]' : 'text-[var(--c-text-2)]'"
            @click="handleLike(item)"
          >
            <span class="text-xl transition-transform duration-200" :class="{ 'scale-120 animate-[community-like-bounce_0.3s_ease]': item.isLiked }"><Heart :size="20" :fill="item.isLiked ? 'currentColor' : 'none'" aria-hidden="true" /></span>
            <span>{{ item.likeCount || 0 }}</span>
          </button>
        </div>
      </div>
    </div>

    <AppLoadFailed v-if="error && !loading && !refreshing" @retry="retry" />

    <div v-if="!error && !loading && !refreshing && list.length === 0" class="community-topic-empty">
      <AppEmpty
        category="community"
        :title="t('topic.empty')"
        :description="t('feature.topic.description')"
        :action-text="t('topic.publish.title')"
        accent="var(--c-topic)"
        action-variant="primary"
        @action="router.push('/topic/publish')"
      />
    </div>
    <div v-if="loading && !refreshing" class="flex items-center justify-center gap-2 py-4 text-sm text-[var(--c-text-3)]"><i class="w-5 h-5 border-2 border-[var(--c-border)] border-t-[var(--c-topic)] rounded-full animate-spin"></i> {{ pullMessages.loading }}</div>
    <div v-if="finished && list.length > 0" class="flex items-center justify-center py-4 text-sm text-[var(--c-text-3)]">{{ pullMessages.noMore }}</div>

    <!-- 图片预览 Lightbox -->
    <div v-if="previewVisible" class="ui-scrim fixed inset-0 z-[2000] bg-black/90 flex items-center justify-center" @click="closeImagePreview">
      <img :src="previewImage" class="max-w-[90%] max-h-[90vh] object-contain" />
    </div>
  </div>
</template>

<style scoped>
.community-topic-empty {
  display: grid;
  min-height: 270px;
  margin: 16px;
  place-items: center;
  align-content: center;
  gap: 12px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-primary-soft);
  color: var(--c-text-2);
  text-align: center;
}

.community-topic-empty__mark {
  display: grid;
  width: 58px;
  height: 58px;
  place-items: center;
  border-radius: var(--radius-card);
  background: color-mix(in srgb, var(--c-topic) 12%, transparent);
  color: var(--c-topic);
  font-size: 30px;
  font-weight: 900;
  line-height: 1;
}

.community-topic-empty h2,
.community-topic-empty p {
  margin: 0;
}

.community-topic-empty h2 {
  color: var(--c-text-1);
  font-size: 20px;
  font-weight: 900;
  letter-spacing: -0.02em;
}

.community-topic-empty p {
  max-width: 320px;
  color: var(--c-text-2);
  font-size: var(--ds-font-callout);
  font-weight: 650;
  line-height: 1.7;
}

.community-topic-empty button {
  min-height: 42px;
  padding: 0 18px;
  border: 0;
  border-radius: var(--radius-control);
  background: var(--c-primary);
  color: var(--c-on-primary);
  cursor: pointer;
  font: inherit;
  font-size: var(--ds-font-callout);
  font-weight: 850;
  box-shadow: none;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.community-topic-empty button:hover {
  transform: translateY(-1px);
  box-shadow: none;
}

@media (max-width: 767px) {
  .community-topic-empty {
    min-height: 230px;
    margin: 14px;
    border-radius: var(--radius-card);
  }
}
</style>
