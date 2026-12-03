<script setup>
import { getDatingProfileAreaPage } from "../../api/datingEndpoints.js"

import { computed, ref, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import CommunityHeader from '../../components/community/CommunityHeader.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { Sparkles } from 'lucide-vue-next'
import { createCommunityPullMessages } from '../community/communityContent'
import { getDatingGradeText, getDatingHomeCopy } from './datingContent'

const router = useRouter()
const { t, locale } = useI18n()
const activeArea = ref(0) // 0 小姐姐 1 小哥哥
const copy = computed(() => getDatingHomeCopy(locale.value))
const pullMessages = computed(() => createCommunityPullMessages(t))

const PAGE_SIZE = 10
const fetchDatingData = async (page) => {
  const start = (page - 1) * PAGE_SIZE
  const res = await getDatingProfileAreaPage(activeArea.value, start)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map((p) => ({
    id: p.profileId,
    name: p.nickname,
    image: p.pictureURL,
    grade: p.grade,
    faculty: p.faculty,
    hometown: p.hometown,
    content: p.content
  })) : []
  return { list, hasMore: list.length >= PAGE_SIZE }
}

const { items: list, error, retry, loading, finished, refreshing, pullY, loadData, handleTouchStart, handleTouchMove, handleTouchEnd } = useScrollLoad(fetchDatingData)
const scrollContainer = ref({ get scrollTop() { return window.pageYOffset || document.documentElement.scrollTop } })

function switchArea(index) {
  if (activeArea.value === index) return
  activeArea.value = index
  list.value = []
  loadData(true)
}

function goDetail(id) {
  router.push(`/dating/detail/${id}`)
}


function getGradeText(grade) {
  return getDatingGradeText(t, grade, copy.value.unknown)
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
    class="community-stream-page community-stream-page--dating community-dating-page min-h-screen bg-[var(--c-bg)] pb-20"
    @touchstart="handleTouchStart"
    @touchmove="handleTouchMove($event, scrollContainer)"
    @touchend="handleTouchEnd"
  >
    <CommunityHeader :title="t('feature.dating.name')" moduleColor="var(--c-dating)" backTo="/">
      <template #right>
        <span class="text-[var(--c-text-2)] cursor-pointer text-base" @click="router.push('/dating/center')">{{ copy.myAction }}</span>
      </template>
    </CommunityHeader>

    <!-- Pull refresh -->
    <div class="flex items-center justify-center overflow-hidden text-sm text-[var(--c-text-3)]" :style="{ height: pullY + 'px' }">
      <span v-if="refreshing" class="flex items-center gap-2"><i class="w-5 h-5 border-2 border-[var(--c-border)] border-t-[var(--c-dating)] rounded-full animate-spin"></i> {{ pullMessages.refreshing }}</span>
      <span v-else-if="pullY > 50">{{ pullMessages.releaseToRefresh }}</span>
      <span v-else-if="pullY > 0">{{ pullMessages.pullToRefresh }}</span>
    </div>

    <!-- Gender Tab -->
    <div class="community-desktop-switch community-dating-switch flex bg-[var(--c-card)] mt-2 h-11" role="tablist" :aria-label="t('feature.dating.name')">
      <button
        type="button"
        role="tab"
        class="community-dating-switch__item"
        :class="{ 'community-dating-switch__item--active': activeArea === 0 }"
        :aria-selected="activeArea === 0"
        @click="switchArea(0)"
      >{{ copy.femaleTab }}</button>
      <button
        type="button"
        role="tab"
        class="community-dating-switch__item"
        :class="{ 'community-dating-switch__item--active': activeArea === 1 }"
        :aria-selected="activeArea === 1"
        @click="switchArea(1)"
      >{{ copy.maleTab }}</button>
    </div>

    <!-- Card list -->
    <div class="community-desktop-card-grid p-4">
      <div
        v-for="(item, index) in list"
        :key="item.id"
        class="ui-panel community-desktop-profile-card bg-[var(--c-surface)] rounded-[var(--radius-card)] border border-[var(--c-border)] mb-4 p-4 overflow-hidden cursor-pointer animate-[slide-up_0.4s_ease_both]"
        :style="{ animationDelay: (index % 10) * 0.05 + 's' }"
        @click="goDetail(item.id)"
      >
        <div class="community-desktop-card-media w-full aspect-square bg-[var(--c-surface-subtle)] rounded-lg overflow-hidden mb-3">
          <img :src="(item.images && item.images[0]) || item.image || '/img/dating/default-avatar.png'" :alt="item.name" class="w-full h-full object-cover" />
        </div>
        <h2 class="community-dating-card-title m-0 mb-1.5 text-xl font-semibold leading-tight">{{ item.name }}</h2>
        <div class="text-[var(--c-text-2)] text-base mt-0.5 leading-relaxed">{{ item.faculty }} {{ getGradeText(item.grade) }} {{ copy.studentSuffix }}</div>
        <div class="text-[var(--c-text-2)] text-base mt-0.5 leading-relaxed">{{ copy.fromPrefix }} {{ item.hometown || copy.unknown }}</div>
        <p class="text-[var(--c-text-2)] text-sm mt-2 leading-relaxed">{{ item.content }}</p>
      </div>
    </div>

    <!-- Empty -->
    <AppLoadFailed v-if="error && !loading && !refreshing" @retry="retry" />

    <div v-if="!error && !loading && !refreshing && list.length === 0" class="community-dating-empty-shell">
      <AppEmpty
        :title="copy.empty"
        :description="t('feature.dating.description')"
        :action-text="copy.publishAction"
        accent="var(--c-dating)"
        action-variant="primary"
        @action="router.push('/dating/publish')"
      >
        <template #icon>
          <Sparkles class="dating-empty-state__icon-mark" aria-hidden="true" />
        </template>
      </AppEmpty>
    </div>

    <!-- Loading -->
    <div v-if="loading && !refreshing" class="flex items-center justify-center gap-2 py-4 text-sm text-[var(--c-text-3)]">
      <i class="w-5 h-5 border-2 border-[var(--c-border)] border-t-[var(--c-dating)] rounded-full animate-spin"></i> {{ pullMessages.loading }}
    </div>
    <div v-if="finished && list.length > 0" class="text-center py-4 text-sm text-[var(--c-text-3)]">{{ pullMessages.noMore }}</div>

    <!-- FAB -->
    <div
      class="community-mobile-only-action fixed right-5 bottom-6 w-12 h-12 rounded-full bg-[var(--c-dating)] shadow-[var(--shadow-md)] flex items-center justify-center z-[100] cursor-pointer transition-transform active:scale-[0.98]"
      @click="router.push('/dating/publish')"
    >
      <span class="text-display leading-none text-white font-light">+</span>
    </div>
  </div>
</template>

<style scoped>
.community-dating-page {
  --dating-accent: var(--c-primary);
  --dating-accent-strong: var(--c-primary);
  --dating-accent-muted: var(--c-text-2);
  --dating-accent-active-text: var(--c-text-1);
  --dating-switch-bg: var(--c-fill-2);
  --dating-switch-border: var(--c-border);
}

.community-dating-switch {
  gap: 4px;
  height: auto;
  padding: 4px;
  border: 1px solid var(--dating-switch-border);
  border-radius: var(--radius-card);
  background: var(--dating-switch-bg);
  overflow: hidden;
}

.community-dating-switch__item {
  display: inline-flex;
  flex: 1;
  min-height: 44px;
  align-items: center;
  justify-content: center;
  padding: 0 12px;
  border: 0;
  border-radius: var(--radius-control);
  background: transparent;
  color: var(--dating-accent-muted) !important;
  cursor: pointer;
  font: inherit;
  font-size: 16px;
  font-weight: 600;
  line-height: 1;
  transition: background 0.18s ease, color 0.18s ease, box-shadow 0.18s ease, transform 0.18s ease;
}

.community-dating-switch__item:hover {
  color: var(--dating-accent-strong) !important;
  background: var(--c-surface-hover);
}

.community-dating-switch__item--active {
  background: var(--c-surface);
  color: var(--dating-accent-active-text) !important;
  box-shadow: 0 0 0 1px var(--c-border);
}

.community-dating-switch__item--active:hover {
  color: var(--dating-accent-active-text) !important;
  background: var(--c-surface);
}

.community-dating-card-title {
  color: var(--dating-accent-strong);
}

.community-dating-empty-shell {
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: color-mix(in srgb, var(--c-dating) 3%, var(--c-surface));
  box-shadow: none;
}

.dating-empty-state__icon-mark {
  width: 28px;
  height: 28px;
}

@media (min-width: 768px) {
  .community-dating-switch {
    margin: 16px;
  }

  .community-dating-switch__item {
    min-height: 48px;
    font-size: var(--ds-font-body);
  }
}
</style>
