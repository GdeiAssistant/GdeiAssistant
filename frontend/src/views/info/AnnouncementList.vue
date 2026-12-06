<template>
  <div class="space-y-3">
    <AppLoading v-if="loading" class="py-12" />

    <AppLoadFailed v-else-if="loadFailed" @retry="loadFirst" />

    <template v-else>
      <div
        v-for="item in list"
        :key="item.id"
        class="ui-panel bg-[var(--c-surface)] border border-[var(--c-border)] rounded-[14px] px-4 py-3.5 cursor-pointer hover:bg-[var(--c-surface-hover)] transition-colors"
        @click="router.push(`/info/announcements/${item.id}`)"
      >
        <div class="flex items-start justify-between gap-3">
          <span class="text-body font-semibold text-[var(--c-text-1)] flex-1">{{ item.title }}</span>
          <span class="text-caption text-[var(--c-text-3)] shrink-0 mt-0.5">{{ item.publishTime }}</span>
        </div>
        <p class="mt-1.5 text-callout text-[var(--c-text-2)] line-clamp-2">{{ item.content }}</p>
      </div>

      <AppEmpty v-if="!list.length" category="messages" :title="t('info.noNotice')" />

      <button
        v-if="hasMore"
        type="button"
        class="ui-panel w-full py-3 text-sm text-[var(--c-text-2)] bg-[var(--c-surface)] border border-[var(--c-border)] rounded-[14px] hover:bg-[var(--c-surface-hover)] transition-colors"
        :disabled="loadingMore"
        @click="loadMore"
      >
        {{ loadingMore ? t('info.loadingMore') : t('info.loadMore') }}
      </button>
    </template>
  </div>
</template>

<script setup>
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { getInformationAnnouncementPage } from "../../api/informationEndpoints.js"

import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'


const router = useRouter()
const { t } = useI18n()
const list = ref([])
const loading = ref(true)
const loadFailed = ref(false)
const loadingMore = ref(false)
const hasMore = ref(false)
const PAGE_SIZE = 10

async function loadPage(start) {
  const res = await getInformationAnnouncementPage(start, PAGE_SIZE)
  if (res?.success && Array.isArray(res.data)) {
    return res.data
  }
  throw new Error('invalid announcement page')
}

async function loadFirst() {
  loading.value = true
  loadFailed.value = false
  try {
    const items = await loadPage(0)
    list.value = items
    hasMore.value = items.length >= PAGE_SIZE
  } catch (_) {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}

onMounted(loadFirst)

async function loadMore() {
  loadingMore.value = true
  try {
    const items = await loadPage(list.value.length)
    list.value = [...list.value, ...items]
    hasMore.value = items.length >= PAGE_SIZE
  } catch (_) {
    // 已加载的公告保留，按钮仍可再次点击
  } finally {
    loadingMore.value = false
  }
}
</script>
