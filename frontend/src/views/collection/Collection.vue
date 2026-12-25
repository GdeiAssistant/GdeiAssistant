<script setup>
import PageBar from '@/components/ui/PageBar.vue'
import CommunitySearchBar from '@/components/community/CommunitySearchBar.vue'
import { BookOpen, ChevronRight } from 'lucide-vue-next'
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useToast } from '@/composables/useToast'

const router = useRouter()
const { t } = useI18n()
const { error: showError } = useToast()
const keyword = ref('')

function doSearch() {
  const value = keyword.value.trim()
  if (!value) {
    showError(t('libraryPage.search.keywordRequired'))
    return
  }
  router.push({ path: '/library/list', query: { keyword: value } })
}
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <PageBar :title="t('libraryPage.heroTitle')" landmark="chenjiaci" @back="router.back()" />

    <div class="subpage-body max-w-lg mx-auto px-4 py-6">
      <CommunitySearchBar
        v-model="keyword"
        class="library-search"
        :placeholder="t('libraryPage.search.keywordPlaceholder')"
        :action="t('libraryPage.search.submit')"
        @search="doSearch"
      />
      <button type="button" class="entry-row" @click="router.push('/library/borrow')">
        <span class="entry-row__icon"><BookOpen :size="22" aria-hidden="true" /></span>
        <span class="entry-row__text">
          <strong>{{ t('libraryPage.home.borrowTitle') }}</strong>
          <span>{{ t('libraryPage.home.borrowDescription') }}</span>
        </span>
        <ChevronRight :size="18" aria-hidden="true" />
      </button>
    </div>
  </div>
</template>

<style scoped>
.library-search { padding: 0 0 16px; }
</style>
