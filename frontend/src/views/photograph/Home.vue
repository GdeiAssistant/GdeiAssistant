<script setup>
import { getPhotographTypePage, postPhotographByIdLike } from "../../api/photographEndpoints.js"

import { onMounted, computed } from 'vue'
import { Heart, MessageCircle } from 'lucide-vue-next'
import { RouterLink, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import { useKeptSelection } from '@/composables/useMachineTranslation'
import CommunityFeed from '@/components/community/CommunityFeed.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { getPhotographCopy } from './photographContent'

const router = useRouter()
const { t, locale } = useI18n()
const activeType = useKeptSelection('photograph.type', 1) // 1: 最美生活照, 2: 最美校园照
const copy = computed(() => getPhotographCopy(locale.value))

const PAGE_SIZE = 10
const fetchPhotographList = async (page) => {
  const start = (page - 1) * PAGE_SIZE
  const type = activeType.value === 1 ? 1 : 0
  const res = await getPhotographTypePage(type, start, PAGE_SIZE)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map((p) => ({
    id: p.id,
    title: p.title,
    description: p.content,
    imgUrl: p.firstImageUrl,
    photoCount: p.count,
    likeCount: p.likeCount ?? 0,
    commentCount: p.commentCount ?? 0,
    isLiked: p.liked === true
  })) : []
  return { list, hasMore: list.length >= PAGE_SIZE }
}

const feed = useScrollLoad(fetchPhotographList)

const setType = (type) => {
  if (activeType.value === type) return
  activeType.value = type
  feed.loadData(true)
}

const toggleLike = (item) => {
  if (item.isLiked) {
    return
  }
  postPhotographByIdLike(item.id).then(() => {
    item.isLiked = true
    item.likeCount++
  }).catch(() => {})
}

onMounted(() => {
  feed.loadData()
})
</script>

<template>
  <div>
    <div class="feed-tabs" role="tablist" :aria-label="t('feature.photograph.name')">
      <button
        v-for="tab in [{ type: 1, label: copy.lifeTab }, { type: 2, label: copy.campusTab }]"
        :key="tab.type"
        type="button"
        role="tab"
        class="feed-tabs__item"
        :class="{ 'feed-tabs__item--active': activeType === tab.type }"
        :aria-selected="activeType === tab.type"
        @click="setType(tab.type)"
      >{{ tab.label }}</button>
    </div>

    <CommunityFeed :feed="feed">
      <template #default="{ items }">
        <ul class="photos">
          <li v-for="item in items" :key="item.id" class="photo">
            <RouterLink :to="`/photograph/detail/${item.id}`" class="photo__link">
              <span class="photo__frame">
                <img :src="item.imgUrl" :alt="item.title" loading="lazy" />
                <span v-if="(item.photoCount || 1) > 1" class="photo__count">{{ copy.formatImageBadge(item.photoCount) }}</span>
              </span>
              <span class="photo__title">{{ item.title }}</span>
              <span class="photo__desc">{{ item.description }}</span>
            </RouterLink>
            <div class="photo__actions">
              <button
                type="button"
                class="feed-action"
                :class="{ 'feed-action--on': item.isLiked }"
                :aria-pressed="item.isLiked"
                :aria-label="copy.formatLikeMetric(item.likeCount)"
                @click="toggleLike(item)"
              >
                <Heart :size="18" :fill="item.isLiked ? 'currentColor' : 'none'" aria-hidden="true" />{{ item.likeCount }}
              </button>
              <RouterLink :to="`/photograph/detail/${item.id}`" class="feed-action" :aria-label="copy.formatCommentMetric(item.commentCount)">
                <MessageCircle :size="18" aria-hidden="true" />{{ item.commentCount }}
              </RouterLink>
            </div>
          </li>
        </ul>
      </template>
      <template #empty>
        <AppEmpty
          category="community"
          :title="copy.empty"
          :description="t('feature.photograph.description')"
          :action-text="copy.publishAction"
          action-variant="primary"
          @action="router.push('/photograph/publish')"
        />
      </template>
    </CommunityFeed>
  </div>
</template>

<style scoped>
.photos { display: grid; grid-template-columns: repeat(auto-fill, minmax(330px, 1fr)); gap: 32px 28px; margin: 26px 0 0; padding: 0; list-style: none; }
.photo__link { display: block; color: var(--c-text-1); font-weight: 400; }
.photo__frame { position: relative; display: block; overflow: hidden; border-radius: 4px; background: var(--c-surface-sunken); aspect-ratio: 4 / 3; }
.photo__frame img { width: 100%; height: 100%; object-fit: cover; }
.photo__count { position: absolute; right: 10px; bottom: 10px; padding: 2px 9px; border-radius: 4px; background: rgb(12 30 43 / 72%); color: #FFFFFF; font-size: 13px; }
.photo__title { display: block; margin-top: 12px; font-size: 18px; font-weight: 600; line-height: 1.5; }
.photo__link:hover .photo__title { color: var(--c-primary); }
.photo__desc { display: -webkit-box; overflow: hidden; color: var(--c-text-2); font-size: 15px; -webkit-box-orient: vertical; -webkit-line-clamp: 2; }
.photo__actions { display: flex; gap: 14px; color: var(--c-text-2); }

@media (max-width: 767px) {
  .photos { gap: 24px; margin-top: 0; grid-template-columns: 1fr; }
  .photo__frame { border-radius: 0; aspect-ratio: 1; }
  .photo__title, .photo__desc, .photo__actions { padding: 0 20px; }
}
</style>
