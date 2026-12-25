<script setup>
import { getExpressPage, postExpressByIdLike, postExpressByIdGuess } from "../../api/expressEndpoints.js"

import { CircleHelp, Heart, MessageCircle } from 'lucide-vue-next'
import { ref, onMounted } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { useToast } from '@/composables/useToast'
import { showErrorTopTips } from '@/utils/toast.js'
import CommunityFeed from '@/components/community/CommunityFeed.vue'

const router = useRouter()
const { t } = useI18n()
const { success: toastSuccess } = useToast()

const PAGE_SIZE = 10
function mapGender(g) {
  if (g === 0) return 'male'
  if (g === 1) return 'female'
  return 'secret'
}
const fetchExpressData = async (page) => {
  const start = (page - 1) * PAGE_SIZE
  const res = await getExpressPage(start, PAGE_SIZE)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map((e) => ({
    id: e.id,
    content: e.content,
    senderName: e.nickname,
    receiverName: e.name,
    senderGender: mapGender(e.selfGender),
    receiverGender: mapGender(e.personGender),
    time: e.publishTime,
    likeCount: e.likeCount ?? 0,
    commentCount: e.commentCount ?? 0,
    isLiked: e.liked === true,
    canGuess: e.canGuess === true,
    guessCount: e.guessSum ?? 0,
    correctCount: e.guessCount ?? 0
  })) : []
  return { list, hasMore: list.length >= PAGE_SIZE }
}

const feed = useScrollLoad(fetchExpressData)

function getGenderColor(gender) {
  if (gender === 'male') return 'var(--express-gender-male)'
  if (gender === 'female') return 'var(--express-gender-female)'
  return 'var(--c-text-1)'
}

function handleLike(item) {
  if (item.isLiked) return
  postExpressByIdLike(item.id).then(() => {
    item.isLiked = true
    item.likeCount = (item.likeCount || 0) + 1
  })
}

const guessDialogVisible = ref(false)
const guessInputValue = ref('')
const guessTargetItem = ref(null)

function openGuessDialog(item) {
  guessTargetItem.value = item
  guessInputValue.value = ''
  guessDialogVisible.value = true
}

function showSuccess(msg) {
  toastSuccess(msg)
}

function confirmGuess() {
  const guessName = guessInputValue.value && guessInputValue.value.trim()
  if (!guessName) {
    showErrorTopTips(t('express.guessRequired'))
    return
  }
  const currentItem = guessTargetItem.value
  if (!currentItem) {
    guessDialogVisible.value = false
    return
  }
  postExpressByIdGuess(currentItem.id, null, { params: { name: guessName } })
    .then((res) => {
      const correct = res?.data === true
      if (correct) {
        currentItem.correctCount = (currentItem.correctCount || 0) + 1
        showSuccess(t('express.guessCorrect'))
      } else {
        showErrorTopTips(t('express.guessWrong'))
      }
      currentItem.guessCount = (currentItem.guessCount || 0) + 1
    })
    .catch(() => {})
  guessDialogVisible.value = false
  guessTargetItem.value = null
  guessInputValue.value = ''
}

function handleGuess(item) {
  // 拦截无效的猜测点击
  if (!item.canGuess) {
    showErrorTopTips(t('express.guessUnavailable'))
    return
  }
  openGuessDialog(item)
}

onMounted(() => {
  feed.loadData()
})
</script>

<template>
  <div class="letters-page">
    <CommunityFeed :feed="feed">
      <template #default="{ items }">
        <ul class="letters">
          <li v-for="item in items" :key="item.id" class="letter">
            <p class="letter__names">
              <span class="letter__name" :style="{ '--gender': getGenderColor(item.senderGender) }">{{ item.senderName }}</span>
              <Heart :size="14" aria-hidden="true" />
              <span class="letter__name" :style="{ '--gender': getGenderColor(item.receiverGender) }">{{ item.receiverName }}</span>
            </p>
            <RouterLink :to="`/express/detail/${item.id}`" class="letter__content display-serif">{{ item.content }}</RouterLink>
            <div class="letter__foot">
              <span>{{ item.time || t('express.justNow') }}</span>
              <button type="button" class="feed-action" :class="{ 'feed-action--on': item.isLiked }" :aria-pressed="item.isLiked" @click="handleLike(item)">
                <Heart :size="17" :fill="item.isLiked ? 'currentColor' : 'none'" aria-hidden="true" />{{ item.likeCount }}
              </button>
              <button type="button" class="feed-action" :class="{ 'letter__guess--off': !item.canGuess }" :title="t('express.guessDialogTitle')" @click="handleGuess(item)">
                <CircleHelp :size="17" aria-hidden="true" />
                <span class="sr-only">{{ t('express.guessDialogTitle') }}</span>{{ item.correctCount }}/{{ item.guessCount }}
              </button>
              <RouterLink :to="`/express/detail/${item.id}`" class="feed-action">
                <MessageCircle :size="17" aria-hidden="true" />{{ item.commentCount }}
              </RouterLink>
            </div>
          </li>
        </ul>
        <p v-if="items.length" class="letters__legend">{{ t('express.legend') }}</p>
      </template>
      <template #empty>
        <AppEmpty
          category="community"
          :title="t('express.empty')"
          :action-text="t('express.emptyAction')"
          action-variant="primary"
          @action="router.push('/express/publish')"
        />
      </template>
    </CommunityFeed>

    <!-- 猜名字 Dialog -->
    <div v-if="guessDialogVisible" class="ui-scrim fixed inset-0 bg-black/50 z-[1000]" @click="guessDialogVisible = false"></div>
    <div v-if="guessDialogVisible" class="ui-modal fixed top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-[80%] max-w-[320px] bg-[var(--c-surface)] rounded-xl z-[1001] overflow-hidden">
      <div class="text-center font-semibold text-base text-[var(--c-text-1)] py-4">{{ t('express.guessDialogTitle') }}</div>
      <div class="px-5 pb-4">
        <input
          type="text"
          class="ui-control w-full px-3 py-2.5 border border-[var(--c-border)] rounded-lg text-sm bg-[var(--c-surface)] outline-none focus:border-[var(--c-primary)] focus:ring-2 focus:ring-[var(--c-primary)]/10"
          :placeholder="t('express.guessPlaceholder')"
          v-model="guessInputValue"
          @keyup.enter="confirmGuess"
        />
      </div>
      <div class="flex border-t border-[var(--c-border)]">
        <button class="flex-1 py-3 text-center text-sm text-[var(--c-text-2)] bg-transparent border-none border-r border-[var(--c-border)] cursor-pointer" @click="guessDialogVisible = false">{{ t('common.cancel') }}</button>
        <button class="flex-1 py-3 text-center text-sm text-[var(--c-primary)] font-semibold bg-transparent border-none cursor-pointer" @click="confirmGuess">{{ t('common.confirm') }}</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.letters-page {
  --express-gender-male: var(--c-course-3-stripe);
  --express-gender-female: var(--c-course-6-stripe);
}

.letters { display: grid; grid-template-columns: repeat(auto-fill, minmax(420px, 1fr)); gap: 0 56px; margin: 0; padding: 0; list-style: none; }
.letter { display: flex; flex-direction: column; padding: 26px 0 10px; border-bottom: 1px solid var(--c-divider); }
.letter__names { display: flex; flex-wrap: wrap; align-items: center; gap: 4px 10px; margin: 0; color: var(--c-text-2); font-size: 15px; }
.letter__name { border-bottom: 2px solid var(--gender); }
.letter__names svg { color: var(--c-kapok); }
.letter__content { flex: 1; margin: 12px 0 8px; color: var(--c-text-1); font-size: 23px; line-height: 1.6; overflow-wrap: anywhere; }
.letter__content:hover { color: var(--c-kapok-ink); }
.letter__foot { display: flex; align-items: center; gap: 16px; color: var(--c-text-2); font-size: 14px; }
.letter__foot > span:first-child { margin-right: auto; }
.letter__foot a:hover { color: var(--c-primary); }
.letter__guess--off { opacity: 0.55; }
.letters__legend { margin: 22px 0 0; color: var(--c-text-2); font-size: 13px; }

@media (max-width: 767px) {
  .letters { display: block; padding: 0 22px; }
  .letter__content { font-size: 21px; }
  .letters__legend { padding: 0 22px; }
}
</style>
