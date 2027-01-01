<script setup>
import { getDatingProfileAreaPage } from "../../api/datingEndpoints.js"

import { computed, onMounted } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import { useKeptSelection } from '@/composables/useMachineTranslation'
import CommunityFeed from '@/components/community/CommunityFeed.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { getDatingGradeText, getDatingHomeCopy } from './datingContent'

const router = useRouter()
const { t, locale } = useI18n()
const activeArea = useKeptSelection('dating.area', 0) // 0 小姐姐 1 小哥哥
const copy = computed(() => getDatingHomeCopy(locale.value))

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

const feed = useScrollLoad(fetchDatingData)

function switchArea(index) {
  if (activeArea.value === index) return
  activeArea.value = index
  feed.items.value = []
  feed.loadData(true)
}


function getGradeText(grade) {
  return getDatingGradeText(t, grade, copy.value.unknown)
}

onMounted(() => {
  feed.loadData()
})
</script>

<template>
  <div>
    <div class="feed-tabs" role="tablist" :aria-label="t('feature.dating.name')">
      <button
        v-for="(label, area) in [copy.femaleTab, copy.maleTab]"
        :key="area"
        type="button"
        role="tab"
        class="feed-tabs__item"
        :class="{ 'feed-tabs__item--active': activeArea === area }"
        :aria-selected="activeArea === area"
        @click="switchArea(area)"
      >{{ label }}</button>
    </div>

    <CommunityFeed :feed="feed">
      <template #default="{ items }">
        <ul class="roommates">
          <li v-for="item in items" :key="item.id">
            <RouterLink :to="`/dating/detail/${item.id}`" class="roommate">
              <img :src="item.image || '/img/dating/default-avatar.png'" :alt="item.name" loading="lazy" />
              <span class="roommate__name">{{ item.name }}</span>
              <span class="roommate__meta">{{ item.faculty }} {{ getGradeText(item.grade) }} {{ copy.studentSuffix }}</span>
              <span class="roommate__meta">{{ copy.fromPrefix }} {{ item.hometown || copy.unknown }}</span>
              <span class="roommate__intro">{{ item.content }}</span>
            </RouterLink>
          </li>
        </ul>
      </template>
      <template #empty>
        <AppEmpty
          category="community"
          :title="copy.empty"
          :description="t('feature.dating.description')"
          :action-text="copy.publishAction"
          action-variant="primary"
          @action="router.push('/dating/publish')"
        />
      </template>
    </CommunityFeed>
  </div>
</template>

<style scoped>
.roommates { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 32px 26px; margin: 26px 0 0; padding: 0; list-style: none; }
.roommate { display: flex; flex-direction: column; color: var(--c-text-1); font-weight: 400; }
.roommate img { width: 100%; margin-bottom: 12px; border-radius: 4px; background: var(--c-surface-sunken); aspect-ratio: 4 / 5; object-fit: cover; }
.roommate__name { font-size: 18px; font-weight: 600; line-height: 1.5; }
.roommate:hover .roommate__name { color: var(--c-primary); }
.roommate__meta { color: var(--c-text-2); font-size: 14px; }
.roommate__intro { margin-top: 6px; font-size: 15px; line-height: 1.65; }

@media (max-width: 767px) {
  .roommates { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 24px 14px; margin-top: 18px; padding: 0 16px; }
}
</style>
