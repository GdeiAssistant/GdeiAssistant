<script setup>
import { getTopicPage, postTopicByIdLike } from "../../api/topicEndpoints.js"

import { Heart } from 'lucide-vue-next'
import { ref, onMounted } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import CommunityFeed from '@/components/community/CommunityFeed.vue'

const router = useRouter()
const { t } = useI18n()
const previewImage = ref('')
const previewVisible = ref(false)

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
    time: topicItem.publishTime,
    images: topicItem.firstImageUrl ? [topicItem.firstImageUrl] : [],
    likeCount: topicItem.likeCount ?? 0,
    isLiked: topicItem.liked === true
  })) : []
  return { list, hasMore: list.length >= PAGE_SIZE }
}

const feed = useScrollLoad(fetchTopicData)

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

onMounted(() => {
  feed.loadData()
})
</script>

<template>
  <div>
    <CommunityFeed :feed="feed">
      <template #default="{ items }">
        <ul class="topics">
          <li v-for="item in items" :key="item.id" class="topic">
            <p class="topic__tag">{{ item.topicTag }}</p>
            <RouterLink :to="`/topic/detail/${item.id}`" class="topic__content">{{ item.content }}</RouterLink>
            <button v-for="(img, idx) in item.images" :key="img" type="button" class="topic__image" @click="openImagePreview(img)">
              <img :src="img" :alt="t('topic.imageAlt', { index: idx + 1 })" loading="lazy" />
            </button>
            <div class="topic__foot">
              <span>{{ item.userName }}</span>
              <span>{{ item.time }}</span>
              <button type="button" class="feed-action" :class="{ 'feed-action--on': item.isLiked }" :aria-pressed="item.isLiked" @click="handleLike(item)">
                <Heart :size="18" :fill="item.isLiked ? 'currentColor' : 'none'" aria-hidden="true" />{{ item.likeCount }}
              </button>
            </div>
          </li>
        </ul>
      </template>
      <template #empty>
        <AppEmpty
          category="community"
          :title="t('topic.empty')"
          :description="t('feature.topic.description')"
          :action-text="t('topic.publish.title')"
          action-variant="primary"
          @action="router.push('/topic/publish')"
        />
      </template>
    </CommunityFeed>

    <!-- 图片预览 Lightbox -->
    <div v-if="previewVisible" class="ui-scrim fixed inset-0 z-[2000] bg-black/90 flex items-center justify-center" @click="closeImagePreview">
      <img :src="previewImage" alt="" class="max-w-[90%] max-h-[90vh] object-contain" />
    </div>
  </div>
</template>

<style scoped>
.topics { display: grid; grid-template-columns: repeat(auto-fill, minmax(420px, 1fr)); gap: 0 56px; margin: 0; padding: 0; list-style: none; }
.topic { display: flex; flex-direction: column; align-items: flex-start; padding: 26px 0 12px; border-bottom: 1px solid var(--c-divider); }
.topic__tag { margin: 0 0 4px; color: var(--c-primary-ink); font-size: 15px; font-weight: 600; }
.topic__tag::before { content: '#'; }
.topic__content { color: var(--c-text-1); font-size: 18px; font-weight: 400; line-height: 1.75; overflow-wrap: anywhere; }
.topic__content:hover { color: var(--c-primary); }
.topic__image { display: block; max-width: 420px; margin: 14px 0 0; padding: 0; border: 0; background: none; cursor: zoom-in; }
.topic__image img { width: 100%; max-height: 320px; border-radius: 4px; object-fit: cover; }
.topic__foot { display: flex; width: 100%; align-items: center; gap: 16px; margin-top: auto; padding-top: 4px; color: var(--c-text-2); font-size: 14px; }
.topic__foot .feed-action { margin-left: auto; }

@media (max-width: 767px) {
  .topics { display: block; padding: 0 20px; }
  .topic { padding-top: 20px; }
  .topic__content { font-size: 17px; }
}
</style>
