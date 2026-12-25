<script setup>
import CommunityOwner from '@/components/community/CommunityOwner.vue'
import { DEFAULT_AVATAR } from '@/components/scenery/scenery.js'
import AppLoading from '@/components/ui/AppLoading.vue'
import { getMarketplaceProfile, postMarketplaceItemStateById } from "../../api/marketplaceEndpoints.js"

import { computed, onMounted, onUnmounted, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { getCurrentUserProfile } from '../../api/user.js'
import CommunityHeader from '../../components/community/CommunityHeader.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'

const router = useRouter()
const route = useRoute()
const { t } = useI18n()

const avatar = ref(DEFAULT_AVATAR)
const nickname = ref('')
const introduction = ref('')
const activeStat = ref('doing')
const doingList = ref([])
const soldList = ref([])
const offList = ref([])
const loading = ref(false)
const actionLoading = ref(false)
const dialogVisible = ref(false)
const dialogMessage = ref('')

const defaultNickname = computed(() => t('marketplace.profile.defaultNickname'))
const defaultIntroduction = computed(() => t('marketplace.profile.defaultIntroduction'))

const emptyText = computed(() => {
  if (activeStat.value === 'doing') return t('marketplace.profile.empty.doing')
  if (activeStat.value === 'sold') return t('marketplace.profile.empty.sold')
  return t('marketplace.profile.empty.off')
})

function showDialog(message) {
  dialogMessage.value = message
  dialogVisible.value = true
}

function getQueryTab() {
  const value = route.query.tab
  if (Array.isArray(value)) {
    return value[0] || ''
  }
  return typeof value === 'string' ? value : ''
}

function normalizeStat(stat) {
  if (stat === 'sold' || stat === 'off') {
    return stat
  }
  return 'doing'
}

function applyRouteState() {
  activeStat.value = normalizeStat(getQueryTab())
}

function setStat(stat) {
  const normalized = normalizeStat(stat)
  if (activeStat.value === normalized && getQueryTab() === normalized) {
    return
  }
  router.replace({
    path: '/marketplace/profile',
    query: {
      ...route.query,
      tab: normalized
    }
  })
}

function mapProfileItem(item) {
  return {
    id: item.id,
    name: item.name || '',
    price: item.price || 0,
    publishTime: item.publishTime || '',
    preview: Array.isArray(item.pictureURL) && item.pictureURL.length > 0 ? item.pictureURL[0] : DEFAULT_AVATAR
  }
}

async function loadUserInfo() {
  const res = await getCurrentUserProfile()
  const data = res?.data || {}
  avatar.value = data.avatar || DEFAULT_AVATAR
  nickname.value = data.nickname || data.username || defaultNickname.value
  introduction.value = data.introduction || defaultIntroduction.value
}

let nextStart = 0
let hasMore = true
let pageGeneration = 0
let loadingMore = false
const loadError = ref(null)
async function loadItems(append = false) {
  if (append && (loadingMore || !hasMore)) return
  if (!append) { pageGeneration++; nextStart = 0; hasMore = true }
  const generation = pageGeneration
  loadingMore = true
  loadError.value = null
  try {
    const res = await getMarketplaceProfile({ params: { start: append ? nextStart : 0 } })
    if (generation !== pageGeneration) return
    const data = res?.data || {}
    if (data.hasMore === true && (!Number.isInteger(data.nextStart) || data.nextStart <= (append ? nextStart : 0))) throw new Error("Invalid pagination cursor")
    const doing = Array.isArray(data.doing) ? data.doing.map(mapProfileItem) : []
    doingList.value = append ? [...doingList.value, ...doing] : doing
    const sold = Array.isArray(data.sold) ? data.sold.map(mapProfileItem) : []
    soldList.value = append ? [...soldList.value, ...sold] : sold
    const off = Array.isArray(data.off) ? data.off.map(mapProfileItem) : []
    offList.value = append ? [...offList.value, ...off] : off
    hasMore = data.hasMore === true
    nextStart = data.nextStart
  } catch (error) { if (generation === pageGeneration) loadError.value = error }
  finally { if (generation === pageGeneration) loadingMore = false }
  await nextTick()
  if (generation === pageGeneration && !loadError.value && hasMore && ({ doing: doingList, sold: soldList, off: offList }[activeStat.value])?.value.length === 0) await loadItems(true)
}
function loadNearBottom() {
  if (document.documentElement.scrollHeight - window.innerHeight - window.scrollY < 200) loadItems(true)
}
onMounted(() => window.addEventListener('scroll', loadNearBottom, { passive: true }))
onUnmounted(() => { pageGeneration++; window.removeEventListener('scroll', loadNearBottom) })

async function loadPage() {
  loading.value = true
  await Promise.allSettled([loadUserInfo(), loadItems()])
  loading.value = false
}

function goDetail(id) {
  router.push(`/marketplace/detail/${id}`)
}

function editItem(id) {
  router.push({ path: '/marketplace/publish', query: { edit: '1', id: String(id) } })
}

async function updateItemState(id, state, confirmText, successText) {
  if (actionLoading.value) return
  if (confirmText && !window.confirm(confirmText)) return
  actionLoading.value = true
  try {
    await postMarketplaceItemStateById(id, null, { params: { state } })
    await loadItems()
    showDialog(successText)
  } finally {
    actionLoading.value = false
  }
}

onMounted(() => {
  applyRouteState()
  loadPage()
})

watch(() => route.fullPath, () => {
  applyRouteState()
  if (hasMore) loadItems(true)
})
</script>

<template>
  <div class="min-h-screen pb-16">
    <CommunityHeader landmark="qilou" :title="t('marketplace.profile.title')" backTo="/marketplace/home" />

    <!-- Profile Header -->
    <CommunityOwner :avatar="avatar" :nickname="nickname" :introduction="introduction" />

    <!-- Status Tabs & Lists -->
    <div class="feed-tabs">
      <button type="button" class="feed-tabs__item" :class="{ 'feed-tabs__item--active': activeStat === 'doing' }" :aria-pressed="activeStat === 'doing'" @click="setStat('doing')">{{ t('marketplace.profile.tab.doing') }}</button>
      <button type="button" class="feed-tabs__item" :class="{ 'feed-tabs__item--active': activeStat === 'sold' }" :aria-pressed="activeStat === 'sold'" @click="setStat('sold')">{{ t('marketplace.profile.tab.sold') }}</button>
      <button type="button" class="feed-tabs__item" :class="{ 'feed-tabs__item--active': activeStat === 'off' }" :aria-pressed="activeStat === 'off'" @click="setStat('off')">{{ t('marketplace.profile.tab.off') }}</button>
    </div>

    <section class="mx-4 mt-4">

      <!-- Doing List -->
      <div v-show="activeStat === 'doing'">
        <AppLoading v-if="loading" :label="t('common.loading')" class="py-6 m-0 bg-[var(--c-surface)] rounded" />
        <template v-else>
          <div v-for="item in doingList" :key="item.id" class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm transition-transform duration-[0.12s] active:scale-[0.98] mb-2 overflow-hidden">
            <div class="relative pl-[75px] p-2 min-h-[60px] border-b border-[var(--c-border)] cursor-pointer" @click="goDetail(item.id)">
              <i class="absolute left-2 top-2 w-[60px] h-[60px] overflow-hidden rounded block">
                <img :src="item.preview" :alt="item.name" class="w-full h-full object-cover">
              </i>
              <h5 class="marketplace-title-accent text-sm leading-5 m-0 mb-1">{{ item.name }}</h5>
              <em class="marketplace-price leading-[18px] not-italic block">¥{{ item.price }}</em>
              <p class="text-[var(--c-text-3)] text-xs m-0">{{ item.publishTime }}</p>
            </div>
            <p class="flex m-0">
              <a class="flex-1 block py-3.5 text-center no-underline cursor-pointer" href="javascript:;" @click.prevent="editItem(item.id)"><b class="block text-[var(--c-text-3)] leading-4 h-4 font-normal">{{ t('common.edit') }}</b></a>
              <a class="flex-1 block py-3.5 text-center no-underline cursor-pointer" href="javascript:;" @click.prevent="updateItemState(item.id, 0, t('marketplace.profile.confirm.off'), t('marketplace.profile.success.off'))"><b class="block text-[var(--c-text-3)] border-l border-[var(--c-border)] leading-4 h-4 font-normal">{{ t('marketplace.profile.action.off') }}</b></a>
              <a class="flex-1 block py-3.5 text-center no-underline cursor-pointer" href="javascript:;" @click.prevent="updateItemState(item.id, 2, t('marketplace.profile.confirm.sold'), t('marketplace.profile.success.sold'))"><b class="block text-[var(--c-text-3)] border-l border-[var(--c-border)] leading-4 h-4 font-normal">{{ t('marketplace.profile.action.markSold') }}</b></a>
            </p>
          </div>
<div v-if="doingList.length === 0" class="community-marketplace-empty-shell">
            <AppEmpty
              :category="loadError ? 'error' : 'life'"
              :title="loadError ? t('common.networkError') : emptyText"
              :description="t('feature.ershou.description')"
              :action-text="loadError ? t('common.retry') : t('marketplace.publish.title')"
              action-variant="primary"
              @action="loadError ? loadItems() : router.push('/marketplace/publish')"
            />
          </div>
        </template>

      </div>

      <!-- Sold List -->
      <div v-show="activeStat === 'sold'">
        <AppLoading v-if="loading" :label="t('common.loading')" class="py-6 m-0 bg-[var(--c-surface)] rounded" />
        <template v-else>
          <div v-for="item in soldList" :key="item.id" class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm transition-transform duration-[0.12s] active:scale-[0.98] mb-2 overflow-hidden">
            <div class="relative pl-[75px] p-2 min-h-[60px] border-b border-[var(--c-border)]">
              <i class="absolute left-2 top-2 w-[60px] h-[60px] overflow-hidden rounded block">
                <img :src="item.preview" :alt="item.name" class="w-full h-full object-cover">
              </i>
              <h5 class="marketplace-title-accent text-sm leading-5 m-0 mb-1">{{ item.name }}</h5>
              <em class="marketplace-price leading-[18px] not-italic block">¥{{ item.price }}</em>
              <p class="text-[var(--c-text-3)] text-xs m-0">{{ item.publishTime }}</p>
            </div>
            <p class="flex m-0">
              <span class="flex-1 block py-3.5 text-center"><b class="block text-[var(--c-text-3)] text-xs font-normal">{{ t('marketplace.profile.soldHint') }}</b></span>
            </p>
          </div>
          <div v-if="soldList.length === 0" class="community-marketplace-empty-shell">
            <AppEmpty
              :category="loadError ? 'error' : 'life'"
              :title="loadError ? t('common.networkError') : emptyText"
              :description="t('feature.ershou.description')"
              :action-text="t('marketplace.profile.tab.doing')"
              @action="setStat('doing')"
            />
          </div>
        </template>

      </div>

      <!-- Off List -->
      <div v-show="activeStat === 'off'">
        <AppLoading v-if="loading" :label="t('common.loading')" class="py-6 m-0 bg-[var(--c-surface)] rounded" />
        <template v-else>
          <div v-for="item in offList" :key="item.id" class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm transition-transform duration-[0.12s] active:scale-[0.98] mb-2 overflow-hidden">
            <div class="relative pl-[75px] p-2 min-h-[60px] border-b border-[var(--c-border)] cursor-pointer" @click="goDetail(item.id)">
              <i class="absolute left-2 top-2 w-[60px] h-[60px] overflow-hidden rounded block">
                <img :src="item.preview" :alt="item.name" class="w-full h-full object-cover">
              </i>
              <h5 class="marketplace-title-accent text-sm leading-5 m-0 mb-1">{{ item.name }}</h5>
              <em class="marketplace-price leading-[18px] not-italic block">¥{{ item.price }}</em>
              <p class="text-[var(--c-text-3)] text-xs m-0">{{ item.publishTime }}</p>
            </div>
            <p class="flex m-0">
              <a class="flex-1 block py-3.5 text-center no-underline cursor-pointer" href="javascript:;" @click.prevent="editItem(item.id)"><b class="block text-[var(--c-text-3)] leading-4 h-4 font-normal">{{ t('common.edit') }}</b></a>
              <a class="flex-1 block py-3.5 text-center no-underline cursor-pointer" href="javascript:;" @click.prevent="updateItemState(item.id, 1, '', t('marketplace.profile.success.relist'))"><b class="block text-[var(--c-text-3)] border-l border-[var(--c-border)] leading-4 h-4 font-normal">{{ t('marketplace.profile.action.relist') }}</b></a>
            </p>
          </div>
          <div v-if="offList.length === 0" class="community-marketplace-empty-shell">
            <AppEmpty
              :category="loadError ? 'error' : 'life'"
              :title="loadError ? t('common.networkError') : emptyText"
              :description="t('feature.ershou.description')"
              :action-text="t('marketplace.profile.tab.doing')"
              @action="setStat('doing')"
            />
          </div>
        </template>

      </div>
    </section>

    <!-- Dialog -->
    <div v-if="dialogVisible">
      <div class="ui-scrim fixed inset-0 bg-black/50 z-[1000]" @click="dialogVisible = false"></div>
      <div class="ui-modal fixed top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 bg-[var(--c-surface)] rounded-xl w-[280px] z-[1001] shadow-lg overflow-hidden">
        <div class="text-center font-semibold text-base text-[var(--c-text-1)] pt-5 pb-2">{{ t('common.hint') }}</div>
        <div class="text-center text-sm text-[var(--c-text-2)] px-5 pb-5">{{ dialogMessage }}</div>
        <div class="border-t border-[var(--c-border)]">
          <button class="marketplace-dialog-confirm w-full py-3 text-center font-medium text-base border-none bg-transparent cursor-pointer" @click="dialogVisible = false">{{ t('common.confirm') }}</button>
        </div>
      </div>
    </div>

    <div class="h-16"></div>
  </div>
</template>

<style scoped>
.marketplace-price {
  color: var(--c-kapok);
  font-weight: 600;
}

.marketplace-title-accent {
  color: var(--c-text-1);
  font-size: 16px;
  font-weight: 600;
}

.marketplace-dialog-confirm {
  color: var(--c-primary);
}

.community-marketplace-empty-shell {
  margin: 0 0 8px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-primary-soft);
  box-shadow: none;
}
</style>
