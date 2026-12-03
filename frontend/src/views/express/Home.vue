<script setup>
import { getExpressPage, postExpressByIdLike, postExpressByIdGuess } from "../../api/expressEndpoints.js"

import { Heart, Star, MessageCircle, Mail } from 'lucide-vue-next'
import { ref, onMounted, onUnmounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useScrollLoad } from '../../composables/useScrollLoad'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { useToast } from '@/composables/useToast'
import { showErrorTopTips } from '@/utils/toast.js'
import CommunityHeader from '../../components/community/CommunityHeader.vue'
import { createCommunityPullMessages } from '../community/communityContent'

const router = useRouter()
const { t } = useI18n()
const { success: toastSuccess } = useToast()
const pullMessages = computed(() => createCommunityPullMessages(t))
// 用于下拉刷新：模拟 scrollTop 为 window 的滚动位置
const scrollContainer = ref({ get scrollTop() { return window.pageYOffset || document.documentElement.scrollTop } })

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

const { items: list, error, retry, loading, finished, refreshing, pullY, loadData, handleTouchStart, handleTouchMove, handleTouchEnd } = useScrollLoad(fetchExpressData)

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

function handleComment(item) {
  router.push(`/express/detail/${item.id}`)
}

function goToDetail(id) {
  router.push(`/express/detail/${id}`)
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
    class="community-express-page bg-[var(--c-bg)] pb-5"
    @touchstart="handleTouchStart"
    @touchmove="handleTouchMove($event, scrollContainer)"
    @touchend="handleTouchEnd"
  >
    <CommunityHeader :title="t('express.title')" moduleColor="var(--c-express)" />

    <!-- 导航栏正下方：居中的浅粉色粗体标题 -->
    <h2 class="express-banner-title editorial-serif text-center text-title font-semibold mx-4 mt-4 mb-5 leading-tight">{{ t('express.bannerTitle') }}</h2>

    <!-- 下拉刷新指示器 -->
    <div class="flex items-center justify-center overflow-hidden text-xs text-[var(--c-text-3)]" :style="{ height: pullY + 'px' }">
      <span v-if="refreshing" class="flex items-center gap-2">
        <i class="w-5 h-5 border-2 border-[var(--c-border)] express-spinner-accent rounded-full animate-spin"></i> {{ pullMessages.refreshing }}
      </span>
      <span v-else-if="pullY > 50">{{ pullMessages.releaseToRefresh }}</span>
      <span v-else-if="pullY > 0">{{ pullMessages.pullToRefresh }}</span>
    </div>

    <!-- 表白卡片列表 -->
    <div class="pb-5">
      <div
        v-for="(item, index) in list"
        :key="item.id"
        class="ui-panel bg-[var(--c-surface)] rounded-[var(--radius-card)] border border-[var(--c-border)] mx-4 mt-4 overflow-hidden animate-[community-slide-up_0.4s_ease_both]"
        :style="{ animationDelay: (index % 10) * 0.05 + 's' }"
        @click="goToDetail(item.id)"
      >
        <div class="text-center text-lg px-4 pt-5 pb-2.5 leading-relaxed">
          <span class="border-b-2 border-dashed" :style="{ borderColor: getGenderColor(item.senderGender), color: getGenderColor(item.senderGender) }">{{ item.senderName }}</span>
          <span class="text-[var(--c-text-2)] mx-1.5"><Heart :size="14" class="inline-block align-[-2px]" aria-hidden="true" /></span>
          <span class="border-b-2 border-dashed" :style="{ borderColor: getGenderColor(item.receiverGender), color: getGenderColor(item.receiverGender) }">{{ item.receiverName }}</span>
        </div>

        <div class="text-center text-base px-5 pt-2.5 pb-5 text-[var(--c-text-1)]">
          {{ item.content }}
        </div>

        <div class="text-right text-xs text-[var(--c-text-3)] px-4 pb-4">
          {{ item.time || t('express.justNow') }}
        </div>

        <div class="flex border-t border-[var(--c-border)] py-2.5">
          <button
            type="button"
            class="flex-1 flex items-center justify-center gap-0.5 py-2.5 bg-transparent border-none border-r border-[var(--c-border)] text-sm cursor-pointer"
            :class="item.isLiked ? 'text-[var(--c-express)] font-bold' : 'text-[var(--c-text-2)]'"
            @click.stop="handleLike(item)"
          >
            <Heart :size="16" :fill="item.isLiked ? 'currentColor' : 'none'" aria-hidden="true" /> {{ item.likeCount || 0 }}
          </button>
          <button
            type="button"
            class="flex-1 flex items-center justify-center gap-0.5 py-2.5 bg-transparent border-none border-r border-[var(--c-border)] text-sm text-[var(--c-text-2)] cursor-pointer"
            :style="{ opacity: item.canGuess ? 1 : 0.4 }"
            @click.stop="handleGuess(item)"
          >
            <span class="mr-1 relative"><Star :size="16" aria-hidden="true" /><sup class="text-[10px] absolute -top-1 -right-1.5">?</sup></span> {{ item.guessCount || 0 }}/{{ item.correctCount || 0 }}
          </button>
          <button
            type="button"
            class="flex-1 flex items-center justify-center gap-0.5 py-2.5 bg-transparent border-none text-sm text-[var(--c-text-2)] cursor-pointer"
            @click.stop="handleComment(item)"
          >
            <MessageCircle :size="16" aria-hidden="true" /> {{ item.commentCount || 0 }}
          </button>
        </div>
      </div>
    </div>

    <!-- 底部图例 -->
    <div class="text-center text-xs text-[var(--c-text-3)] px-4 pt-4 pb-5 leading-relaxed">
      {{ t('express.legend') }}
    </div>

    <!-- 空状态 -->
    <AppLoadFailed v-if="error && !loading && !refreshing" @retry="retry" />

    <div v-if="!error && !loading && !refreshing && list.length === 0" class="ui-empty-state flex flex-col items-center py-16 text-[var(--c-text-3)]">
      <Mail class="mb-3" :size="40" :stroke-width="1.5" aria-hidden="true" />
      <p class="text-sm">{{ t('express.empty') }}</p>
      <button
        type="button"
        class="mt-4 inline-flex min-h-[40px] items-center rounded-[var(--radius-control)] bg-[var(--c-primary)] px-4 text-sm font-semibold text-[var(--c-on-primary)] transition-colors hover:bg-[var(--c-primary-hover)]"
        @click="router.push('/express/publish')"
      >
        {{ t('express.emptyAction') }}
      </button>
    </div>

    <!-- 上拉加载更多 -->
    <div v-if="loading && !refreshing" class="flex items-center justify-center gap-2 py-4 text-sm text-[var(--c-text-3)]">
      <i class="w-5 h-5 border-2 border-[var(--c-border)] express-spinner-accent rounded-full animate-spin"></i>
      <span>{{ pullMessages.loading }}</span>
    </div>
    <div v-if="finished && list.length > 0" class="flex items-center justify-center py-4 text-sm text-[var(--c-text-3)]">
      <span>{{ pullMessages.noMore }}</span>
    </div>

    <!-- 猜名字 Dialog -->
    <div v-if="guessDialogVisible" class="ui-scrim fixed inset-0 bg-black/50 z-[1000]" @click="guessDialogVisible = false"></div>
    <div v-if="guessDialogVisible" class="ui-modal fixed top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-[80%] max-w-[320px] bg-[var(--c-surface)] rounded-xl z-[1001] overflow-hidden">
      <div class="text-center font-semibold text-base text-[var(--c-text-1)] py-4">{{ t('express.guessDialogTitle') }}</div>
      <div class="px-5 pb-4">
        <input
          type="text"
          class="ui-control w-full px-3 py-2.5 border border-[var(--c-border)] rounded-lg text-sm bg-[var(--c-surface)] outline-none focus:border-[var(--c-express)] focus:ring-2 focus:ring-[var(--c-express)]/10"
          :placeholder="t('express.guessPlaceholder')"
          v-model="guessInputValue"
          @keyup.enter="confirmGuess"
        />
      </div>
      <div class="flex border-t border-[var(--c-border)]">
        <button class="flex-1 py-3 text-center text-sm text-[var(--c-text-2)] bg-transparent border-none border-r border-[var(--c-border)] cursor-pointer" @click="guessDialogVisible = false">{{ t('common.cancel') }}</button>
        <button class="flex-1 py-3 text-center text-sm text-[var(--c-express)] font-semibold bg-transparent border-none cursor-pointer" @click="confirmGuess">{{ t('common.confirm') }}</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.community-express-page {
  --express-gender-male: color-mix(in srgb, var(--c-info) 72%, var(--c-express));
  --express-gender-female: color-mix(in srgb, var(--c-danger) 42%, var(--c-express));
}

.express-banner-title {
  color: color-mix(in srgb, var(--c-express) 78%, var(--c-text-1));
}

.express-spinner-accent {
  border-top-color: color-mix(in srgb, var(--c-express) 86%, var(--c-text-1)) !important;
}

[data-theme="dark"] .community-express-page {
  --express-gender-male: color-mix(in srgb, var(--c-info) 68%, var(--c-text-1));
  --express-gender-female: color-mix(in srgb, var(--c-express) 56%, var(--c-text-1));
}

[data-theme="dark"] .express-banner-title {
  color: color-mix(in srgb, var(--c-express) 52%, var(--c-text-1));
}
</style>
