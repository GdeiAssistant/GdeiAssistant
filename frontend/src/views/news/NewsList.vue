<script setup>
import PageBar from '@/components/ui/PageBar.vue'
import { getInformationNewsTypePage } from "../../api/informationEndpoints.js"

import AppEmpty from '@/components/ui/AppEmpty.vue'
import { Building2, GraduationCap, Megaphone, Newspaper } from 'lucide-vue-next'
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { NEWS_TABS } from './newsContent'
import { useKeptSelection } from '@/composables/useMachineTranslation'


const router = useRouter()
const { t } = useI18n()

const TAB_ICONS = {
  school: Newspaper,
  department: Building2,
  notice: Megaphone,
  academic: GraduationCap
}

const tabs = NEWS_TABS.map((tab) => ({
  ...tab,
  icon: TAB_ICONS[tab.iconKey]
}))

const PAGE_SIZE = 15
const activeType = useKeptSelection('news.type', 1)
const newsList = ref([])
const page = ref(1)
const isLoading = ref(false)
const finished = ref(false)
const loadError = ref(false)

function goBack() {
  router.back()
}

function openDetail(item) {
  if (!item?.id) return
  router.push({
    name: 'NewsDetail',
    params: { id: item.id },
    query: {
      type: String(activeType.value),
      title: item.title || '',
      date: item.date || ''
    }
  })
}

function loadNews() {
  if (isLoading.value || finished.value) return
  isLoading.value = true
  loadError.value = false
  const start = (page.value - 1) * PAGE_SIZE
  const type = activeType.value
  getInformationNewsTypePage(type, start, PAGE_SIZE)
    .then((res) => {
      const list = res?.data ?? []
      const mapped = list.map((item) => ({
        id: item.id,
        title: item.title,
        date: item.publishDate || ''
      }))
      newsList.value.push(...mapped)
      if (mapped.length < PAGE_SIZE) {
        finished.value = true
      }
    })
    .catch(() => {
      loadError.value = true
      if (page.value === 1) finished.value = true
    })
    .finally(() => {
      isLoading.value = false
    })
}

function retryLoadNews() {
  finished.value = false
  loadError.value = false
  loadNews()
}

function switchTab(type) {
  if (type === activeType.value) return
  activeType.value = type
  newsList.value = []
  page.value = 1
  finished.value = false
  loadError.value = false
  loadNews()
}

function handleScroll(e) {
  const { scrollTop, clientHeight, scrollHeight } = e.target
  const distanceToBottom = scrollHeight - Math.ceil(scrollTop) - clientHeight
  const isBottom = distanceToBottom <= 100

  if (isBottom && !isLoading.value && !finished.value) {
    page.value++
    loadNews()
  }
}

onMounted(() => {
  loadNews()
})
</script>

<template>
  <div class="news-page page-sky h-screen w-full overflow-hidden flex flex-col">
    <!-- Sticky header -->
    <PageBar class="news-page__header" :title="t('info.news')" landmark="tower" @back="goBack" />

    <!-- Category tabs: under page header at >= 1024px, bottom bar on phones -->
    <nav class="news-tabs" role="tablist" :aria-label="t('info.news')">
      <button
        v-for="tab in tabs"
        :key="tab.type"
        type="button"
        role="tab"
        class="news-tabs__item"
        :class="{ 'news-tabs__item--active': activeType === tab.type }"
        :aria-selected="activeType === tab.type"
        @click="switchTab(tab.type)"
      >
        <component :is="tab.icon" class="news-tabs__icon" aria-hidden="true" />
        <span class="news-tabs__label">{{ t(tab.labelKey) }}</span>
      </button>
    </nav>

    <!-- Scrollable content area -->
    <div
      class="news-page__scroll flex-1 overflow-y-auto"
      style="-webkit-overflow-scrolling: touch;"
      @scroll="handleScroll"
    >
      <div class="max-w-lg mx-auto px-4 py-4">
        <div class="ui-panel bg-[var(--c-surface)] rounded-xl border border-[var(--c-border)] divide-y divide-[var(--c-border)]">
          <a
            v-for="item in newsList"
            :key="item.id"
            href="javascript:;"
            class="flex items-center justify-between px-4 py-3.5 hover:bg-[var(--c-surface-hover)] transition-colors no-underline"
            @click="openDetail(item)"
          >
            <span class="text-sm text-[var(--c-text)] break-words mr-3">{{ item.title }}</span>
            <span class="shrink-0 text-xs text-[var(--c-text-3)]">{{ item.date }}</span>
          </a>
        </div>

        <!-- Status indicators -->
        <AppEmpty
          v-if="loadError && newsList.length === 0"
          category="error"
          role="alert"
          :title="t('news.loadFailed')"
          :action-text="t('common.retry')"
          @action="retryLoadNews"
        />
        <div v-else-if="isLoading" class="flex items-center justify-center gap-2 py-6 text-sm text-[var(--c-text-2)]">
          <span class="inline-block w-4 h-4 border-2 border-[var(--c-primary)] border-t-transparent rounded-full animate-spin"></span>
          {{ t('common.loading') }}
        </div>
        <div v-else-if="finished && newsList.length > 0" class="text-center py-6 text-sm text-[var(--c-text-3)]">
          {{ t('news.noMore') }}
        </div>
        <AppEmpty
          v-else-if="!isLoading && finished && newsList.length === 0 && !loadError"
          category="messages"
          :title="t('news.empty')"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.news-page__header {
  order: 1;
}

.news-page__scroll {
  order: 2;
}

.news-tabs {
  order: 3;
  display: flex;
  flex-shrink: 0;
  padding: 0 8px env(safe-area-inset-bottom, 0px);
  border-top: 1px solid var(--c-border);
  background: color-mix(in srgb, var(--c-surface) 94%, transparent);
  backdrop-filter: blur(12px);
}

.news-tabs__item {
  position: relative;
  display: flex;
  flex: 1;
  min-height: 56px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  border: 0;
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
  font: inherit;
  transition: color 0.15s ease;
}

.news-tabs__item--active {
  color: var(--c-primary);
}

.news-tabs__item--active::before {
  position: absolute;
  top: 0;
  left: 50%;
  width: 24px;
  height: 2px;
  border-radius: 0 0 2px 2px;
  background: var(--c-primary);
  content: '';
  transform: translateX(-50%);
}

.news-tabs__item:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: -4px;
  border-radius: var(--radius-control);
}

.news-tabs__icon {
  width: 20px;
  height: 20px;
  flex: none;
  stroke-width: 1.75;
}

.news-tabs__label {
  font-size: 12px;
  font-weight: 600;
  line-height: 1;
  white-space: nowrap;
}

@media (min-width: 1024px) {
  /* Title, tabs and list share one column. */
  .news-page__header.subpage-bar { width: 100%; max-width: 720px; margin: 0 auto; }
  .news-page__scroll > div { max-width: 720px; padding: 20px 40px 48px; }

  .news-tabs {
    order: 2;
    width: 100%;
    max-width: 640px;
    justify-content: flex-start;
    gap: 28px;
    margin: 8px auto 0;
    overflow-x: auto;
    padding: 0;
    border-top: 0;
    border-bottom: 1px solid var(--c-border);
    background: transparent;
    backdrop-filter: none;
  }

  .news-page__scroll {
    order: 3;
  }

  .news-tabs__item {
    flex: 0 0 auto;
    min-height: 48px;
    flex-direction: row;
    gap: 8px;
    padding: 0;
  }

  .news-tabs__item:hover {
    color: var(--c-text-1);
  }

  .news-tabs__item--active,
  .news-tabs__item--active:hover {
    color: var(--c-primary);
  }

  .news-tabs__item--active::before {
    top: auto;
    bottom: 0;
    left: 0;
    right: 0;
    width: auto;
    border-radius: 2px 2px 0 0;
    transform: none;
  }

  .news-tabs__icon {
    width: 18px;
    height: 18px;
  }

  .news-tabs__label {
    font-size: var(--ds-font-callout);
  }
}

@media (prefers-reduced-motion: reduce) {
  .news-tabs__item {
    transition: none;
  }
}
</style>
