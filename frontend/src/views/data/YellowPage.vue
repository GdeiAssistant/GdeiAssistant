<script setup>
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { getDataYellowpage } from "../../api/dataEndpoints.js"

import { ChevronLeft } from 'lucide-vue-next'
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useToast } from '@/composables/useToast'


const router = useRouter()
const { t } = useI18n()
const { loading: showLoading, hideLoading } = useToast()

const loading = ref(false)
const loadFailed = ref(false)
const yellowPageData = ref({ type: [], data: [] })

const groupedData = computed(() => {
  const groups = {}
  yellowPageData.value.type.forEach((type) => {
    groups[type.typeCode] = {
      typeCode: type.typeCode,
      typeName: type.typeName,
      items: []
    }
  })
  yellowPageData.value.data.forEach((item) => {
    if (groups[item.typeCode]) {
      groups[item.typeCode].items.push(item)
    }
  })
  return Object.values(groups).filter((g) => g.items.length > 0)
})

function loadYellowPage() {
  loading.value = true
  loadFailed.value = false
  showLoading(t('common.loading'))
  getDataYellowpage()
    .then((res) => {
      loading.value = false
      hideLoading()
      if (res.success && res.data) {
        yellowPageData.value = res.data
      } else {
        loadFailed.value = true
      }
    })
    .catch(() => {
      loadFailed.value = true
      loading.value = false
      hideLoading()
    })
}

onMounted(() => {
  loadYellowPage()
})
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <div class="subpage-bar">
      <button type="button" class="subpage-bar__back" @click="router.back()">
        <ChevronLeft :size="18" aria-hidden="true" />
        <span>{{ t('common.back') }}</span>
      </button>
      <span class="subpage-bar__title">{{ t('yellowPage.title') }}</span>
      <span aria-hidden="true"></span>
    </div>

    <div class="subpage-body max-w-lg mx-auto px-4 py-6">
      <AppLoading v-if="loading" :label="t('common.loading')" class="py-14" />

      <AppLoadFailed v-else-if="loadFailed" @retry="loadYellowPage" />

      <div v-else class="space-y-5">
        <div
          v-for="(group, groupIndex) in groupedData"
          :key="groupIndex"
        >
          <h3 class="editorial-eyebrow mb-2.5">{{ group.typeName }}</h3>
          <div class="ui-panel bg-[var(--c-surface)] rounded-[var(--radius-card)] border border-[var(--c-border)] divide-y divide-[var(--c-divider)]">
            <a
              v-for="(item, index) in group.items"
              :key="index"
              :href="item.majorPhone ? `tel:${item.majorPhone}` : 'javascript:'"
              class="flex items-center justify-between px-4 py-3.5 text-sm hover:bg-[var(--c-surface-hover)] transition-colors no-underline text-[var(--c-text)]"
            >
              <span>{{ item.section }}</span>
              <span class="text-[var(--c-text-3)]">&rsaquo;</span>
            </a>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
