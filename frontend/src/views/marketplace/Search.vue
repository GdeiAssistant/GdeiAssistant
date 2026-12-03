<script setup>
import { getMarketplaceKeywordPage } from "../../api/marketplaceEndpoints.js"

import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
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
  <div class="min-h-screen bg-[var(--c-bg)] pb-5">
    <CommunityHeader :title="t('marketplace.searchTitle')" moduleColor="var(--c-ershou)" :showBack="true" @back="router.back()" backTo="" />

    <!-- 搜索栏 -->
    <div class="flex items-center px-4 py-2.5 bg-[var(--c-bg)]">
      <div class="flex-1 flex items-center bg-[var(--c-surface)] rounded-full px-3 py-1.5 shadow-sm">
        <i class="inline-block w-4 h-4 shrink-0 mr-1.5 bg-[url('data:image/svg+xml,%3Csvg%20xmlns=%27http://www.w3.org/2000/svg%27%20viewBox=%270%200%2024%2024%27%20fill=%27%239ca3af%27%3E%3Cpath%20d=%27M15.5%2014h-.79l-.28-.27C15.41%2012.59%2016%2011.11%2016%209.5%2016%205.91%2013.09%203%209.5%203S3%205.91%203%209.5%205.91%2016%209.5%2016c1.61%200%203.09-.59%204.23-1.57l.27.28v.79l5%204.99L20.49%2019l-4.99-5zm-6%200C7.01%2014%205%2011.99%205%209.5S7.01%205%209.5%205%2014%207.01%2014%209.5%2011.99%2014%209.5%2014z%27/%3E%3C/svg%3E')] bg-center bg-contain bg-no-repeat"></i>
        <input type="text" :placeholder="t('marketplace.searchPlaceholder')" v-model="keywordInput" @keyup.enter="doSearch" class="flex-1 border-none outline-none text-sm bg-transparent min-w-0 text-[var(--c-text-1)]" />
      </div>
      <span class="marketplace-action-link text-body ml-4 whitespace-nowrap cursor-pointer font-medium" @click="doSearch">{{ t('marketplace.searchAction') }}</span>
    </div>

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

      <div v-if="!error && !loading && !refreshing && list.length === 0" class="ui-empty-state flex flex-col items-center py-16 text-[var(--c-text-3)]">
        <div class="text-3xl mb-3">?</div>
        <p class="text-sm">{{ t('marketplace.searchEmpty') }}</p>
      </div>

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
    <div v-if="!keyword" class="ui-empty-state flex flex-col items-center py-16 text-[var(--c-text-3)]">
      <p class="text-sm">{{ t('marketplace.searchPrompt') }}</p>
    </div>
  </div>
</template>

<style scoped>
.marketplace-action-link {
  color: color-mix(in srgb, var(--c-ershou) 84%, var(--c-text-1));
}

.marketplace-action-link:hover {
  color: color-mix(in srgb, var(--c-ershou) 92%, var(--c-text-1));
}

.marketplace-action-icon {
  color: color-mix(in srgb, var(--c-ershou) 82%, var(--c-text-1));
}

.marketplace-spinner-accent {
  border-top-color: color-mix(in srgb, var(--c-ershou) 86%, var(--c-text-1)) !important;
}

.marketplace-price {
  color: var(--c-warning-ink);
}

</style>
