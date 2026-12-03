<script setup>
import { getMarketplaceItemTypePage } from "../../api/marketplaceEndpoints.js"

import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import CommunityHeader from '../../components/community/CommunityHeader.vue'
import { createCommunityPullMessages, createMarketplaceCategoryNames } from '../community/communityContent'

const route = useRoute()
const router = useRouter()
const { t, locale } = useI18n()
const scrollContainer = ref(null)

const typeNames = computed(() => createMarketplaceCategoryNames(locale.value))
const pullMessages = computed(() => createCommunityPullMessages(t))
const PAGE_SIZE = 10

const typeId = computed(() => {
  const t = route.query.type
  const num = parseInt(t, 10)
  return isNaN(num) || num < 0 || num > 11 ? null : num
})

const typeName = computed(() => {
  if (typeId.value === null) return t('marketplace.categoryTitle')
  return typeNames.value[typeId.value] ?? t('marketplace.categoryTitle')
})

function mapMarketplaceItemToCard(item) {
  return {
    id: item.id,
    title: item.name,
    desc: item.description,
    price: item.price,
    coverImg: Array.isArray(item.pictureURL) && item.pictureURL.length > 0 ? item.pictureURL[0] : ''
  }
}

const fetchTypeData = async (page) => {
  if (typeId.value === null) {
    return { list: [], hasMore: false }
  }
  const start = (page - 1) * PAGE_SIZE
  const res = await getMarketplaceItemTypePage(typeId.value, start)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map(mapMarketplaceItemToCard) : []
  return {
    list,
    hasMore: list.length >= PAGE_SIZE
  }
}

const { items: list, error, retry, loading, finished, refreshing, pullY, loadData, handleScroll, handleTouchStart, handleTouchMove, handleTouchEnd } = useScrollLoad(fetchTypeData)

function goDetail(id) {
  router.push(`/marketplace/detail/${id}`)
}

onMounted(() => {
  loadData(true)
})

watch(
  () => route.query.type,
  () => {
    loadData(true)
  }
)
</script>

<template>
  <div class="min-h-screen bg-[var(--c-bg)] pb-5">
    <CommunityHeader :title="typeName" moduleColor="var(--c-ershou)" :showBack="true" @back="router.back()" backTo="" />

    <!-- 滚动容器 -->
    <div
      class="h-[calc(100vh-51px)] overflow-y-auto overscroll-y-contain"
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
        <p class="text-sm">{{ t('marketplace.emptyByCategory') }}</p>
        <button
          type="button"
          class="mt-4 inline-flex min-h-[40px] items-center rounded-[var(--radius-control)] bg-[var(--c-primary)] px-4 text-sm font-semibold text-[var(--c-on-primary)] transition-colors hover:bg-[var(--c-primary-hover)]"
          @click="router.push('/marketplace/publish')"
        >
          {{ t('marketplace.emptyAction') }}
        </button>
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
  </div>
</template>

<style scoped>
.marketplace-action-link {
  color: color-mix(in srgb, var(--c-ershou) 86%, var(--c-primary));
}

.marketplace-action-link:hover {
  color: var(--c-primary-hover);
}

.marketplace-action-icon {
  color: color-mix(in srgb, var(--c-ershou) 82%, var(--c-primary));
}

.marketplace-spinner-accent {
  border-top-color: color-mix(in srgb, var(--c-ershou) 86%, var(--c-text-1)) !important;
}

.marketplace-price {
  color: var(--c-warning-ink);
}

</style>
