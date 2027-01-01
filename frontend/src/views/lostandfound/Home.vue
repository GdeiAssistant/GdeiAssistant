<script setup>
import { onMounted } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { getLostFoundFeed } from '../../api/lostandfoundEndpoints.js'
import { useScrollLoad } from '../../composables/useScrollLoad'
import { useKeptSelection } from '@/composables/useMachineTranslation'
import CommunityFeed from '@/components/community/CommunityFeed.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'

const router = useRouter()
const { t } = useI18n()
const activeType = useKeptSelection('lostandfound.type', 0) // 0: 寻物, 1: 招领
const PAGE_SIZE = 10

function mapItemToCard(item) {
  return {
    id: item.id,
    title: item.name,
    desc: item.description,
    meta: [item.location, item.publishTime].filter(Boolean).join('　'),
    type: item.lostType,
    images: Array.isArray(item.pictureURL) ? item.pictureURL : []
  }
}

const fetchLostData = async (page) => {
  const start = (page - 1) * PAGE_SIZE
  const res = await getLostFoundFeed(activeType.value, start)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map(mapItemToCard) : []
  return { list, hasMore: list.length >= PAGE_SIZE }
}

const feed = useScrollLoad(fetchLostData)

function switchType(type) {
  activeType.value = type
  feed.loadData(true)
}

onMounted(() => {
  feed.loadData()
})
</script>

<template>
  <div>
    <div class="feed-tabs" role="tablist" :aria-label="t('lostandfound.title')">
      <button
        v-for="(label, type) in [t('lostandfound.tab.lost'), t('lostandfound.tab.found')]"
        :key="type"
        type="button"
        role="tab"
        class="feed-tabs__item"
        :class="{ 'feed-tabs__item--active': activeType === type }"
        :aria-selected="activeType === type"
        @click="switchType(type)"
      >{{ label }}</button>
    </div>

    <CommunityFeed :feed="feed">
      <template #default="{ items }">
        <ul class="lost-list">
          <li v-for="item in items" :key="item.id">
            <RouterLink :to="`/lostandfound/detail/${item.id}`" class="lost-item">
              <img v-if="item.images.length" :src="item.images[0]" alt="" loading="lazy" />
              <span class="lost-item__body">
                <span class="lost-item__badge" :class="{ 'lost-item__badge--found': item.type === 1 }">
                  {{ item.type === 0 ? t('lostandfound.badge.lost') : t('lostandfound.badge.found') }}
                </span>
                <span class="lost-item__name">{{ item.title }}</span>
                <span class="lost-item__desc">{{ item.desc }}</span>
                <span v-if="item.meta" class="lost-item__meta">{{ item.meta }}</span>
              </span>
            </RouterLink>
          </li>
        </ul>
      </template>
      <template #empty>
        <AppEmpty
          category="life"
          :title="activeType === 0 ? t('lostandfound.emptyLost') : t('lostandfound.emptyFound')"
          :description="t('feature.lostandfound.description')"
          :action-text="t('lostandfound.publish.title')"
          action-variant="primary"
          @action="router.push('/lostandfound/publish')"
        />
      </template>
    </CommunityFeed>
  </div>
</template>

<style scoped>
.lost-list { display: grid; grid-template-columns: repeat(auto-fill, minmax(420px, 1fr)); column-gap: 56px; margin: 0; padding: 0; list-style: none; }

.lost-item {
  display: flex;
  height: 100%;
  gap: 20px;
  padding: 22px 0;
  border-bottom: 1px solid var(--c-divider);
  color: var(--c-text-1);
  font-weight: 400;
}

.lost-item img { width: 116px; height: 116px; flex: none; border-radius: 4px; background: var(--c-surface-sunken); object-fit: cover; }
.lost-item__body { display: flex; min-width: 0; flex-direction: column; }
.lost-item__badge { color: var(--c-kapok); font-size: 14px; font-weight: 600; }
.lost-item__badge--found { color: var(--c-course-3-ink); }
.lost-item__name { font-size: 18px; font-weight: 600; line-height: 1.5; }
.lost-item:hover .lost-item__name { color: var(--c-primary); }
.lost-item__desc { display: -webkit-box; overflow: hidden; font-size: 15px; -webkit-box-orient: vertical; -webkit-line-clamp: 2; }
.lost-item__meta { margin-top: 2px; color: var(--c-text-2); font-size: 14px; }

@media (max-width: 767px) {
  .lost-list { display: block; padding: 0 20px; }
  .lost-item { gap: 16px; padding: 18px 0; }
  .lost-item img { width: 92px; height: 92px; }
}
</style>
