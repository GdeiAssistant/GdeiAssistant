<script setup>
import CommunityOwner from '@/components/community/CommunityOwner.vue'
import { DEFAULT_AVATAR } from '@/components/scenery/scenery.js'
import AppLoading from '@/components/ui/AppLoading.vue'
import { getLostFoundProfile, postLostFoundItemByIdDidfound } from "../../api/lostandfoundEndpoints.js"

import { computed, onMounted, onUnmounted, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { getCurrentUserProfile } from '../../api/user.js'
import CommunityHeader from '../../components/community/CommunityHeader.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'

const router = useRouter()
const route = useRoute()
const { t } = useI18n()
const activeStat = ref('lost')
const avatar = ref(DEFAULT_AVATAR)
const nickname = ref('')
const introduction = ref('')
const lostList = ref([])
const foundList = ref([])
const didFoundList = ref([])
const loading = ref(false)
const actionLoading = ref(false)
const dialogVisible = ref(false)
const dialogMessage = ref('')

const defaultNickname = computed(() => t('lostandfound.profile.defaultNickname'))
const defaultIntroduction = computed(() => t('lostandfound.profile.defaultIntroduction'))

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
  if (stat === 'found' || stat === 'didfound') {
    return stat
  }
  return 'lost'
}

function applyRouteState() {
  activeStat.value = normalizeStat(getQueryTab())
}

function switchStat(stat) {
  const normalized = normalizeStat(stat)
  if (activeStat.value === normalized && getQueryTab() === normalized) {
    return
  }
  router.replace({
    path: '/lostandfound/profile',
    query: {
      ...route.query,
      tab: normalized
    }
  })
}

function mapItem(item) {
  return {
    id: item.id,
    name: item.name || '',
    publishTime: item.publishTime || '',
    image: Array.isArray(item.pictureURL) && item.pictureURL.length > 0 ? item.pictureURL[0] : DEFAULT_AVATAR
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
    const res = await getLostFoundProfile({ params: { start: append ? nextStart : 0 } })
    if (generation !== pageGeneration) return
    if (res && res.success === false) throw new Error(res.message || 'load failed')
    const data = res?.data || {}
    if (data.hasMore === true && (!Number.isInteger(data.nextStart) || data.nextStart <= (append ? nextStart : 0))) throw new Error("Invalid pagination cursor")
    const lost = Array.isArray(data.lost) ? data.lost.map(mapItem) : []
    lostList.value = append ? [...lostList.value, ...lost] : lost
    const found = Array.isArray(data.found) ? data.found.map(mapItem) : []
    foundList.value = append ? [...foundList.value, ...found] : found
    const didfound = Array.isArray(data.didfound) ? data.didfound.map(mapItem) : []
    didFoundList.value = append ? [...didFoundList.value, ...didfound] : didfound
    hasMore = data.hasMore === true
    nextStart = data.nextStart
  } catch (error) { if (generation === pageGeneration) loadError.value = error }
  finally { if (generation === pageGeneration) loadingMore = false }
  await nextTick()
  if (generation === pageGeneration && !loadError.value && hasMore && ({ lost: lostList, found: foundList, didfound: didFoundList }[activeStat.value])?.value.length === 0) await loadItems(true)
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

function editItem(id) {
  router.push({ path: '/lostandfound/publish', query: { edit: '1', id: String(id) } })
}

function goDetail(id) {
  router.push(`/lostandfound/detail/${id}`)
}

async function confirmDidFound(id) {
  if (actionLoading.value) return
  if (!window.confirm(t('lostandfound.profile.confirm.didFound'))) return
  actionLoading.value = true
  try {
    await postLostFoundItemByIdDidfound(id)
    await loadItems()
    showDialog(t('lostandfound.profile.success.didFound'))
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
  <div class="community-lostandfound-page min-h-screen">
    <CommunityHeader landmark="diaolou" :title="t('lostandfound.profile.title')" backTo="/lostandfound/home" />

    <!-- Profile Header -->
    <CommunityOwner :avatar="avatar" :nickname="nickname" :introduction="introduction" />

    <!-- Status Section -->
    <div class="feed-tabs">
      <button type="button" class="feed-tabs__item" :class="{ 'feed-tabs__item--active': activeStat === 'lost' }" :aria-pressed="activeStat === 'lost'" @click="switchStat('lost')">{{ t('lostandfound.profile.tab.lost') }}</button>
      <button type="button" class="feed-tabs__item" :class="{ 'feed-tabs__item--active': activeStat === 'found' }" :aria-pressed="activeStat === 'found'" @click="switchStat('found')">{{ t('lostandfound.profile.tab.found') }}</button>
      <button type="button" class="feed-tabs__item" :class="{ 'feed-tabs__item--active': activeStat === 'didfound' }" :aria-pressed="activeStat === 'didfound'" @click="switchStat('didfound')">{{ t('lostandfound.profile.tab.didFound') }}</button>
    </div>

    <section class="mx-4 mt-4">

      <div class="relative">
        <!-- Lost list -->
        <div :class="activeStat !== 'lost' ? 'hidden!' : 'block'">
          <div v-if="loading" class="relative pt-[170px] min-h-[200px] text-center">
            <AppLoading :label="t('common.loading')" class="mb-6" />
          </div>
          <template v-else>
            <div v-if="lostList.length === 0" class="community-lostandfound-profile-empty-shell">
              <AppEmpty
                :category="loadError ? 'error' : 'life'"
                :role="loadError ? 'alert' : undefined"
                :title="loadError ? t('common.loadFailed') : t('lostandfound.profile.empty.lost')"
                :description="loadError ? t('common.loadFailedHint') : t('feature.lostandfound.description')"
                :action-text="loadError ? t('common.retry') : t('lostandfound.publish.title')"
                action-variant="primary"
                @action="loadError ? loadItems() : router.push('/lostandfound/publish')"
              />
            </div>
            <div v-for="item in lostList" :key="item.id" class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm transition-transform duration-[0.12s] active:scale-[0.98] mb-2">
              <div class="relative pl-[75px] p-2 min-h-[60px] border-b border-[var(--c-border)] cursor-pointer" @click="goDetail(item.id)">
                <i class="absolute left-2 w-[60px] h-[60px] overflow-hidden block rounded">
                  <img :src="item.image" alt="" class="w-full h-full object-cover" />
                </i>
                <h5 class="community-lostandfound-title text-sm leading-5 m-0 mb-1 p-0">{{ item.name }}</h5>
                <p class="text-[var(--c-text-3)] text-xs m-0 p-0">{{ item.publishTime }}</p>
              </div>
              <p class="flex m-0">
                <a class="flex-1 block py-3.5 no-underline cursor-pointer" href="javascript:;" @click.prevent="editItem(item.id)"><b class="block text-[var(--c-text-3)] text-center leading-4 h-4 font-normal">{{ t('common.edit') }}</b></a>
                <a class="flex-1 block py-3.5 no-underline cursor-pointer" href="javascript:;" @click.prevent="confirmDidFound(item.id)"><b class="block text-[var(--c-text-3)] border-l border-[var(--c-border)] text-center leading-4 h-4 font-normal">{{ t('lostandfound.profile.action.didFound') }}</b></a>
              </p>
            </div>
          </template>
        </div>

        <!-- Found list -->
        <div :class="activeStat !== 'found' ? 'hidden!' : 'block'">
          <div v-if="loading" class="relative pt-[170px] min-h-[200px] text-center">
            <AppLoading :label="t('common.loading')" class="mb-6" />
          </div>
          <template v-else>
            <div v-if="foundList.length === 0" class="community-lostandfound-profile-empty-shell">
              <AppEmpty
                :category="loadError ? 'error' : 'life'"
                :role="loadError ? 'alert' : undefined"
                :title="loadError ? t('common.loadFailed') : t('lostandfound.profile.empty.found')"
                :description="loadError ? t('common.loadFailedHint') : t('feature.lostandfound.description')"
                :action-text="loadError ? t('common.retry') : t('lostandfound.publish.title')"
                action-variant="primary"
                @action="loadError ? loadItems() : router.push('/lostandfound/publish')"
              />
            </div>
            <div v-for="item in foundList" :key="item.id" class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm transition-transform duration-[0.12s] active:scale-[0.98] mb-2">
              <div class="relative pl-[75px] p-2 min-h-[60px] border-b border-[var(--c-border)] cursor-pointer" @click="goDetail(item.id)">
                <i class="absolute left-2 w-[60px] h-[60px] overflow-hidden block rounded">
                  <img :src="item.image" alt="" class="w-full h-full object-cover" />
                </i>
                <h5 class="community-lostandfound-title text-sm leading-5 m-0 mb-1 p-0">{{ item.name }}</h5>
                <p class="text-[var(--c-text-3)] text-xs m-0 p-0">{{ item.publishTime }}</p>
              </div>
              <p class="flex m-0">
                <a class="flex-1 block py-3.5 no-underline cursor-pointer" href="javascript:;" @click.prevent="editItem(item.id)"><b class="block text-[var(--c-text-3)] text-center leading-4 h-4 font-normal">{{ t('common.edit') }}</b></a>
                <a class="flex-1 block py-3.5 no-underline cursor-pointer" href="javascript:;" @click.prevent="confirmDidFound(item.id)"><b class="block text-[var(--c-text-3)] border-l border-[var(--c-border)] text-center leading-4 h-4 font-normal">{{ t('lostandfound.profile.action.didFound') }}</b></a>
              </p>
            </div>
          </template>
        </div>

        <!-- Did Found list -->
        <div :class="activeStat !== 'didfound' ? 'hidden!' : 'block'">
          <div v-if="loading" class="relative pt-[170px] min-h-[200px] text-center">
            <AppLoading :label="t('common.loading')" class="mb-6" />
          </div>
          <template v-else>
            <div v-if="didFoundList.length === 0" class="community-lostandfound-profile-empty-shell">
              <AppEmpty
                :category="loadError ? 'error' : 'life'"
                :role="loadError ? 'alert' : undefined"
                :title="loadError ? t('common.loadFailed') : t('lostandfound.profile.empty.didFound')"
                :description="loadError ? t('common.loadFailedHint') : t('feature.lostandfound.description')"
                :action-text="loadError ? t('common.retry') : t('lostandfound.profile.tab.lost')"
                :action-variant="loadError ? 'primary' : 'secondary'"
                @action="loadError ? loadItems() : switchStat('lost')"
              />
            </div>
            <div v-for="item in didFoundList" :key="item.id" class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm transition-transform duration-[0.12s] active:scale-[0.98] mb-2">
              <div class="relative pl-[75px] p-2 min-h-[60px] border-b border-[var(--c-border)]">
                <i class="absolute left-2 w-[60px] h-[60px] overflow-hidden block rounded">
                  <img :src="item.image" alt="" class="w-full h-full object-cover" />
                </i>
                <h5 class="community-lostandfound-title text-sm leading-5 m-0 mb-1 p-0">{{ item.name }}</h5>
                <p class="text-[var(--c-text-3)] text-xs m-0 p-0">{{ item.publishTime }}</p>
              </div>
            </div>
          </template>
        </div>
      </div>
    </section>

    <!-- Dialog -->
    <div v-if="dialogVisible">
      <div class="ui-scrim fixed inset-0 bg-black/50 z-[1000]" @click="dialogVisible = false"></div>
      <div class="ui-modal fixed top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 bg-[var(--c-surface)] rounded-xl w-[280px] z-[1001] shadow-lg overflow-hidden">
        <div class="text-center font-semibold text-base text-[var(--c-text-1)] pt-5 pb-2">{{ t('common.hint') }}</div>
        <div class="text-center text-sm text-[var(--c-text-2)] px-5 pb-5">{{ dialogMessage }}</div>
        <div class="border-t border-[var(--c-border)]">
          <button class="community-lostandfound-dialog-confirm w-full py-3 text-center font-medium text-base border-none bg-transparent cursor-pointer" @click="dialogVisible = false">{{ t('common.confirm') }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.community-lostandfound-title {
  color: var(--c-text-1);
  font-size: 16px;
  font-weight: 600;
}

.community-lostandfound-dialog-confirm {
  color: var(--c-primary);
}

.community-lostandfound-profile-empty-shell {
  margin-bottom: 8px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-primary-soft);
  box-shadow: none;
}
</style>
