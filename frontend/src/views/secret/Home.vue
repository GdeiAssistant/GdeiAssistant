<script setup>
import { getSecretInfoPage, postSecretByIdLike } from "../../api/secretEndpoints.js"

import { onMounted } from 'vue'
import { AudioLines, MessageCircle, ThumbsUp } from 'lucide-vue-next'
import { RouterLink, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import { useThemeMode } from '../../composables/useThemeMode'
import { getThemeBg, getThemeTextColor } from '../../utils/secretPalette'
import CommunityFeed from '@/components/community/CommunityFeed.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'

const router = useRouter()
const { t } = useI18n()
const PAGE_SIZE = 10

function mapSecretItem(s) {
  return {
    id: s.id,
    content: s.content,
    type: s.type,
    theme: s.theme,
    likeCount: s.likeCount ?? 0,
    commentCount: s.commentCount ?? 0,
    liked: s.liked === 1
  }
}

const fetchSecretData = async (page) => {
  const start = (page - 1) * PAGE_SIZE
  const res = await getSecretInfoPage(start, PAGE_SIZE)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map(mapSecretItem) : []
  return { list, hasMore: list.length >= PAGE_SIZE }
}

const feed = useScrollLoad(fetchSecretData)

function toggleLike(item) {
  if (item.liked) {
    postSecretByIdLike(item.id, null, { params: { like: 0 } }).then(() => {
      item.liked = false
      item.likeCount--
    }).catch(() => {})
  } else {
    postSecretByIdLike(item.id, null, { params: { like: 1 } }).then(() => {
      item.liked = true
      item.likeCount++
    }).catch(() => {})
  }
}

const isDark = useThemeMode()
const noteBg = (theme) => getThemeBg(theme, isDark.value)
const noteText = (theme) => getThemeTextColor(theme, isDark.value)

onMounted(() => {
  feed.loadData()
})
</script>

<template>
  <CommunityFeed :feed="feed">
    <template #default="{ items }">
      <ul class="notes">
        <li
          v-for="item in items"
          :key="item.id"
          class="note"
          :style="{ backgroundColor: noteBg(item.theme), color: noteText(item.theme) }"
        >
          <RouterLink :to="`/secret/detail/${item.id}`" class="note__content">
            <template v-if="item.type === 0">{{ item.content }}</template>
            <AudioLines v-else :size="44" :stroke-width="1.6" role="img" :aria-label="t('secret.voiceAlt')" />
          </RouterLink>
          <div class="note__actions">
            <button type="button" class="feed-action" :aria-pressed="item.liked" @click="toggleLike(item)">
              <ThumbsUp :size="17" :fill="item.liked ? 'currentColor' : 'none'" aria-hidden="true" />{{ item.likeCount }}
            </button>
            <RouterLink :to="`/secret/detail/${item.id}`" class="feed-action">
              <MessageCircle :size="17" aria-hidden="true" />{{ item.commentCount }}
            </RouterLink>
          </div>
        </li>
      </ul>
    </template>
    <template #empty>
      <AppEmpty
        category="community"
        :title="t('secret.empty')"
        :description="t('feature.secret.description')"
        :action-text="t('secret.publishAction')"
        @action="router.push('/secret/publish')"
      />
    </template>
  </CommunityFeed>
</template>

<style scoped>
.notes { margin: 12px 0 0; padding: 0; columns: 3 280px; column-gap: 20px; list-style: none; }
.note { break-inside: avoid; margin-bottom: 20px; padding: 24px 24px 8px; }
.note__content { display: block; min-height: 84px; color: inherit; font-size: 17px; font-weight: 400; line-height: 1.8; overflow-wrap: anywhere; }
.note__content:hover { color: inherit; text-decoration: underline; text-decoration-thickness: 1px; text-underline-offset: 5px; }
.note__actions { display: flex; gap: 18px; margin-top: 6px; }
.note a.feed-action:hover { color: inherit; }

@media (max-width: 767px) {
  .notes { margin-top: 18px; padding: 0 16px; columns: 2; column-gap: 12px; }
  .note { margin-bottom: 12px; padding: 16px 16px 2px; }
  .note__content { min-height: 60px; font-size: 16px; line-height: 1.7; }
}
</style>
