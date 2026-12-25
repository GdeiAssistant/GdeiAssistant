<script setup>
import CommunitySearchBar from '@/components/community/CommunitySearchBar.vue'
import { getMarketplaceKeywordPage } from "../../api/marketplaceEndpoints.js"

import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { useToast } from '../../composables/useToast'
import CommunityHeader from '../../components/community/CommunityHeader.vue'
import { createCommunityPullMessages } from '../community/communityContent'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const keywordInput = ref('')
const scrollContainer = ref(null)
const { toast } = useToast()
const pullMessages = computed(() => createCommunityPullMessages(t))

const keyword = computed(() => route.query.keyword ?? '')
const PAGE_SIZE = 10

function mapMarketplaceItemToCard(item) {
  return {
    id: item.id,
    title: item.name,
    desc: item.description,
    price: item.price,
    coverImg: Array.isArray(item.pictureURL) && item.pictureURL.length > 0 ? item.pictureURL[0] : ''
  }
}

const fetchSearchData = async (page) => {
  const k = (route.query.keyword ?? '').trim()
  if (k === '') {
    return { list: [], hasMore: false }
  }
  const start = (page - 1) * PAGE_SIZE
  const res = await getMarketplaceKeywordPage(k, start)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map(mapMarketplaceItemToCard) : []
  return {
    list,
    hasMore: list.length >= PAGE_SIZE
  }
}

const { items: list, error, retry, loading, finished, refreshing, pullY, loadData, handleScroll, handleTouchStart, handleTouchMove, handleTouchEnd } = useScrollLoad(fetchSearchData)

function doSearch() {
  if (!keywordInput.value || keywordInput.value.trim() === '') {
    toast({ message: t('marketplace.searchRequired') })
    return
  }
  const k = keywordInput.value.trim()
  router.push({ path: '/marketplace/search', query: { keyword: k } })
}

function goDetail(id) {
  router.push(`/marketplace/detail/${id}`)
}

onMounted(() => {
  keywordInput.value = keyword.value
  if (keyword.value) {
    loadData(true)
  }
})

watch(
  keyword,
  (val) => {
    keywordInput.value = val
    if (val) {
      loadData(true)
    }
  },
  { immediate: false }
)
</script>

<template>
  <div class="min-h-screen pb-5">
    <CommunityHeader landmark="qilou" :title="t('marketplace.searchTitle')" :showBack="true" @back="router.back()" backTo="" />

    <CommunitySearchBar v-model="keywordInput" :placeholder="t('marketplace.searchPlaceholder')" :action="t('marketplace.searchAction')" @search="doSearch" />

    <!-- 滚动容器 -->
    <div
      v-if="keyword"
      class="h-[calc(100vh-100px)] overflow-y-auto overscroll-y-contain"
      style="-webkit-overflow-scrolling: touch"
      ref="scrollContainer"
      @scroll="handleScroll"
      @touchstart="handleTouchStart"
      @touchmove="handleTouchMove($event, scrollContainer)"
      @touchend="handleTouchEnd"
    >
      <!-- 下拉刷新指示器 -->
      <div class="flex items-center justify-center overflow-hidden text-sm text-[var(--c-text-3)]" :style="{ height: pullY + 'px' }">
        <span v-if="refreshing" class="flex items-center gap-2">
          <i class="w-5 h-5 border-2 border-[var(--c-border)] marketplace-spinner-accent rounded-full animate-spin"></i> {{ pullMessages.refreshing }}
        </span>
        <span v-else-if="pullY > 50">{{ pullMessages.releaseToRefresh }}</span>
        <span v-else-if="pullY > 0">{{ pullMessages.pullToRefresh }}</span>
      </div>

      <!-- 商品双列网格 -->
      <div v-if="list.length > 0" class="grid grid-cols-2 gap-2.5 p-2.5">
        <div
          v-for="item in list"
          :key="item.id"
          class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm transition-transform duration-[0.12s] active:scale-[0.98] overflow-hidden cursor-pointer"
          @click="goDetail(item.id)"
        >
          <div class="w-full aspect-square overflow-hidden bg-[var(--c-border)]">
            <img :src="item.coverImg" :alt="item.title" class="w-full h-full object-cover block" />
          </div>
          <h3 class="text-sm font-medium text-[var(--c-text-1)] mx-2 mt-2 p-0 line-clamp-2 leading-snug">{{ item.title }}</h3>
          <p class="text-xs text-[var(--c-text-3)] mx-2 mt-1 p-0 truncate">{{ item.desc }}</p>
          <em class="block text-base font-semibold marketplace-price mx-2 mt-1.5 mb-2 p-0 not-italic">{{ item.price }}</em>
        </div>
      </div>

      <!-- 空状态 -->
      <AppLoadFailed v-if="error && !loading && !refreshing" @retry="retry" />

      <AppEmpty
        v-if="!error && !loading && !refreshing && list.length === 0"
        category="no-results"
        :title="t('marketplace.searchEmpty')"
      />

      <!-- 上拉加载更多 -->
      <div v-if="loading && !refreshing" class="flex items-center justify-center gap-2 py-4 text-sm text-[var(--c-text-3)]">
        <i class="w-5 h-5 border-2 border-[var(--c-border)] marketplace-spinner-accent rounded-full animate-spin"></i>
        <span>{{ pullMessages.loading }}</span>
      </div>
      <div v-if="finished && list.length > 0" class="flex items-center justify-center py-4 text-sm text-[var(--c-text-3)]">
        <span>{{ pullMessages.noMore }}</span>
      </div>
    </div>

    <!-- 未输入关键词提示 -->
  </div>
</template>

<style scoped>
.marketplace-spinner-accent {
  border-top-color: color-mix(in srgb, var(--c-primary) 86%, var(--c-text-1)) !important;
}

.marketplace-price {
  color: var(--c-warning-ink);
}

</style>
