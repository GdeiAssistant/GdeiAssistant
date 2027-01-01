<script setup>
import CommunitySearchBar from '@/components/community/CommunitySearchBar.vue'
import { DEFAULT_AVATAR } from '@/components/scenery/scenery.js'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import AppLoading from '@/components/ui/AppLoading.vue'
import { postTopicByIdLike, getTopicKeywordPage050 } from "../../api/topicEndpoints.js"

import { Heart } from 'lucide-vue-next'
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { showErrorTopTips } from '@/utils/toast.js'
import { useKeptSelection } from '@/composables/useMachineTranslation'
import CommunityHeader from '../../components/community/CommunityHeader.vue'

const router = useRouter()
const { t } = useI18n()
const keyword = ref('')
const searchedKeyword = useKeptSelection('topic.keyword', '')
const searchResults = ref([])
const searching = ref(false)
const hasSearched = ref(false)
const searchError = ref(false)

function handleLike(item) {
  if (item.isLiked) return
  postTopicByIdLike(item.id)
    .then(() => {
      item.isLiked = true
      item.likeCount = (item.likeCount || 0) + 1
    })
}

function doSearch() {
  const trimmedKeyword = keyword.value && keyword.value.trim()
  if (!trimmedKeyword) {
    hasSearched.value = false
    searchError.value = false
    searchResults.value = []
    showErrorTopTips(t('topic.searchRequired'))
    return
  }
  searching.value = true
  searchError.value = false
  hasSearched.value = true
  searchedKeyword.value = trimmedKeyword
  getTopicKeywordPage050(trimmedKeyword)
    .then((res) => {
      if (res && res.success === false) {
        searchResults.value = []
        searchError.value = true
        return
      }
      const rawList = res?.data || []
      searchResults.value = Array.isArray(rawList) ? rawList.map((item) => ({
        id: item.id,
        topicTag: item.topic,
        content: item.content,
        userName: item.username || t('topic.anonymousUser'),
        userAvatar: DEFAULT_AVATAR,
        time: item.publishTime,
        images: item.firstImageUrl ? [item.firstImageUrl] : [],
        likeCount: item.likeCount ?? 0,
        isLiked: item.liked === true
      })) : []
    })
    .catch(() => {
      searchResults.value = []
      searchError.value = true
    })
    .finally(() => {
      searching.value = false
    })
}

function getImageGridCols(count) {
  if (count === 1) return 'grid-cols-1'
  if (count === 2) return 'grid-cols-2'
  return 'grid-cols-3'
}

onMounted(() => {
  if (!searchedKeyword.value) return
  keyword.value = searchedKeyword.value
  doSearch()
})
</script>

<template>
  <div class=" min-h-screen pb-16">
    <CommunityHeader landmark="tower" :title="t('topic.searchTitle')" @back="router.back()" backTo="" showBack />

    <CommunitySearchBar v-model="keyword" :placeholder="t('topic.searchPlaceholder')" :action="t('topic.searchAction')" @search="doSearch" />

    <AppLoading v-if="searching" :label="t('topic.searching')" class="py-4" />
    <AppLoadFailed v-else-if="searchError" @retry="doSearch" />
    <AppEmpty
      v-else-if="hasSearched && searchResults.length === 0"
      category="no-results"
      :title="t('topic.searchEmpty')"
    />
    <div v-else-if="searchResults.length > 0" class="p-4 flex flex-col gap-4">
      <div
        v-for="(item, index) in searchResults"
        :key="item.id"
        class="ui-panel bg-[var(--c-surface)] rounded-xl p-4 shadow-sm animate-[community-slide-up_0.3s_ease_both]"
        :style="{ animationDelay: (index * 0.05) + 's' }"
      >
        <div class="flex items-center mb-3">
          <img :src="item.userAvatar || DEFAULT_AVATAR" class="w-10 h-10 rounded-full object-cover mr-3" />
          <div class="flex-1">
            <div class="text-sm font-semibold text-[var(--c-text-1)] mb-1">{{ item.userName }}</div>
            <div class="text-xs text-[var(--c-text-3)]">{{ item.time }}</div>
          </div>
        </div>
        <div class="mb-3 leading-relaxed text-sm text-[var(--c-text-1)]">
          <span class="text-[var(--c-primary)] text-base font-medium mr-1.5">{{ item.topicTag }}</span>
          <span class="text-[var(--c-text-1)]">{{ item.content }}</span>
        </div>
        <div v-if="item.images && item.images.length > 0" class="mb-3 grid gap-1.5" :class="[getImageGridCols(Math.min(item.images.length, 3))]">
          <div
            v-for="(img, idx) in item.images.slice(0, 3)"
            :key="idx"
            class="aspect-square rounded-md overflow-hidden bg-[var(--c-fill-2)]"
          >
            <img :src="img" class="w-full h-full object-cover" />
          </div>
        </div>
        <div class="flex justify-end pt-2 border-t border-[var(--c-border)]">
          <button
            type="button"
            class="flex items-center gap-1 bg-none border-none text-sm cursor-pointer px-2 py-1 rounded transition-all duration-200"
            :class="item.isLiked ? 'text-[var(--c-primary)]' : 'text-[var(--c-text-2)]'"
            @click="handleLike(item)"
          >
            <span class="text-xl transition-transform duration-200" :class="{ 'scale-120 animate-[community-like-bounce_0.3s_ease]': item.isLiked }"><Heart :size="20" :fill="item.isLiked ? 'currentColor' : 'none'" aria-hidden="true" /></span>
            <span>{{ item.likeCount || 0 }}</span>
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
