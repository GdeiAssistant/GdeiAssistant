<script setup>
import { getMarketplaceItemPage } from "../../api/marketplaceEndpoints.js"

import { ref, onMounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import { useToast } from '../../composables/useToast'
import CommunityFeed from '@/components/community/CommunityFeed.vue'
import { createMarketplaceCategoryNames } from '../community/communityContent'
import { Search } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'

const router = useRouter()
const { t, locale } = useI18n()
const keyword = ref('')
const { toast } = useToast()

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

const fetchHomeData = async (page) => {
  const start = (page - 1) * PAGE_SIZE
  const res = await getMarketplaceItemPage(start)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map(mapMarketplaceItemToCard) : []
  return {
    list,
    hasMore: list.length >= PAGE_SIZE
  }
}

const feed = useScrollLoad(fetchHomeData)
const categoryNames = computed(() => createMarketplaceCategoryNames(locale.value))

function doSearch() {
  if (!keyword.value || keyword.value.trim() === '') {
    toast({ message: t('marketplace.searchRequired') })
    return
  }
  const k = keyword.value.trim()
  router.push({ path: '/marketplace/search', query: { keyword: k } })
}

onMounted(() => {
  feed.loadData()
})
</script>

<template>
  <div class="market">
    <div class="market__tools">
      <nav class="feed-tabs market__categories" :aria-label="t('marketplace.title')">
        <RouterLink
          v-for="(name, typeId) in categoryNames"
          :key="typeId"
          :to="{ path: '/marketplace/type', query: { type: typeId } }"
          class="feed-tabs__item"
        >{{ name }}</RouterLink>
      </nav>
      <form class="market__search" role="search" @submit.prevent="doSearch">
        <Search :size="18" aria-hidden="true" />
        <input v-model="keyword" type="search" enterkeyhint="search" :aria-label="t('marketplace.searchPlaceholder')" :placeholder="t('marketplace.searchPlaceholder')" />
      </form>
    </div>

    <CommunityFeed v-slot="{ items }" :feed="feed">
      <ul class="market__grid">
        <li v-for="item in items" :key="item.id">
          <RouterLink :to="`/marketplace/detail/${item.id}`" class="market__item">
            <img v-if="item.coverImg" :src="item.coverImg" alt="" loading="lazy" />
            <span class="market__price tabular-num">¥{{ item.price }}</span>
            <span class="market__name">{{ item.title }}</span>
            <span class="market__desc">{{ item.desc }}</span>
          </RouterLink>
        </li>
      </ul>
    </CommunityFeed>
  </div>
</template>

<style scoped>
.market__tools { display: flex; align-items: flex-end; gap: 32px; margin-bottom: 24px; }
.market__categories { min-width: 0; flex: 1; flex-wrap: wrap; gap: 0 20px; }
.market__categories .feed-tabs__item { font-weight: 400; }

.market__search {
  display: flex;
  width: 260px;
  height: 46px;
  flex: none;
  align-items: center;
  gap: 10px;
  padding: 0 14px;
  border: 1px solid var(--c-border);
  border-radius: 6px;
  background: var(--c-surface);
  color: var(--c-text-2);
}

.market__search:focus-within { border-color: var(--c-primary); box-shadow: 0 0 0 3px color-mix(in srgb, var(--c-primary) 18%, transparent); }
.market__search input { min-width: 0; min-height: 44px; flex: 1; border: 0; background: none; font-size: 15px; outline: none; }

/* Photos keep their own proportions, so listings fall into uneven columns. */
.market__grid { margin: 0; padding: 0; columns: 4 220px; column-gap: 24px; list-style: none; }
.market__grid li { break-inside: avoid; padding-bottom: 28px; }
.market__item { display: flex; flex-direction: column; color: var(--c-text-1); font-weight: 400; }
.market__item img { width: 100%; max-height: 420px; margin-bottom: 10px; border-radius: 4px; background: var(--c-surface-sunken); object-fit: cover; }
.market__price { color: var(--c-kapok); font-size: 21px; font-weight: 600; line-height: 1.35; }
.market__name { font-size: 16px; font-weight: 600; line-height: 1.5; }
.market__item:hover .market__name { color: var(--c-primary); }
.market__desc { color: var(--c-text-2); font-size: 14px; line-height: 1.6; }

@media (max-width: 767px) {
  .market__categories { flex-wrap: nowrap; }
  .market__tools { flex-direction: column-reverse; align-items: stretch; gap: 6px; margin: 0 0 16px; }
  .market__search { width: auto; margin: 16px 20px 0; }
  .market__grid { padding: 0 16px; columns: 2; column-gap: 14px; }
  .market__grid li { padding-bottom: 22px; }
}
</style>
