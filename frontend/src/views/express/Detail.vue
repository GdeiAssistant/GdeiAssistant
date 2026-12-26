<script setup>
import { postExpressByIdLike, postExpressByIdGuess, postExpressByIdComment, getExpressById, getExpressByIdComment } from "../../api/expressEndpoints.js"

import { Heart, CircleHelp, MessageCircle } from 'lucide-vue-next'
import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

import { useToast } from '@/composables/useToast'
import { showErrorTopTips } from '@/utils/toast.js'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { isTemporaryFailure } from '@/utils/loadError'
import CommunityHeader from '../../components/community/CommunityHeader.vue'
import ReportButton from '../../components/community/ReportButton.vue'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const { success: toastSuccess } = useToast()
const item = ref(null)
const comments = ref([])
const detailFailed = ref(false)
const commentsFailed = ref(false)
const commentInput = ref('')
const submitting = ref(false)

function mapGender(g) {
  if (g === 0) return 'male'
  if (g === 1) return 'female'
  return 'secret'
}

function getGenderColor(gender) {
  if (gender === 'male') return 'var(--express-gender-male)'
  if (gender === 'female') return 'var(--express-gender-female)'
  return 'var(--c-text-1)'
}

function handleLike() {
  if (!item.value || item.value.isLiked) return
  postExpressByIdLike(item.value.id).then(() => {
    item.value.isLiked = true
    item.value.likeCount++
  })
}

const guessDialogVisible = ref(false)
const guessInputValue = ref('')

function openGuessDialog() {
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
  postExpressByIdGuess(item.value.id, null, { params: { name: guessName } })
    .then((res) => {
      const correct = res?.data === true
      if (correct) {
        item.value.correctCount = (item.value.correctCount || 0) + 1
        showSuccess(t('express.guessCorrect'))
      } else {
        showErrorTopTips(t('express.guessWrong'))
      }
      item.value.guessCount = (item.value.guessCount || 0) + 1
    })
    .catch(() => {})
  guessDialogVisible.value = false
  guessInputValue.value = ''
}

function handleGuess() {
  // 拦截无效的猜测点击
  if (!item.value.canGuess) {
    showErrorTopTips(t('express.guessUnavailable'))
    return
  }
  openGuessDialog()
}

function submitComment() {
  if (!commentInput.value || commentInput.value.trim() === '') {
    showErrorTopTips(t('express.detail.commentRequired'))
    return
  }
  if (commentInput.value.trim().length > 50) {
    showErrorTopTips(t('express.detail.commentTooLong'))
    return
  }
  submitting.value = true
  postExpressByIdComment(route.params.id, null, { params: { comment: commentInput.value.trim() } })
    .then(() => {
      comments.value.push({
        id: comments.value.length + 1,
        nickname: t('express.detail.me'),
        comment: commentInput.value.trim(),
        publishTime: t('express.justNow')
      })
      commentInput.value = ''
      item.value.commentCount = (item.value.commentCount || 0) + 1
      submitting.value = false
    })
    .catch(() => { submitting.value = false })
}

async function loadDetail() {
  detailFailed.value = false
  try {
    const res = await getExpressById(route.params.id)
    const e = res?.data
    if (e && res.success !== false) {
      item.value = {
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
      }
    } else {
      item.value = null
    }
  } catch (err) {
    item.value = null
    if (isTemporaryFailure(err)) detailFailed.value = true
  }
}

async function loadComments() {
  commentsFailed.value = false
  try {
    const res = await getExpressByIdComment(route.params.id)
    const raw = res?.data || []
    comments.value = Array.isArray(raw) ? raw.map((c) => ({
      id: c.id,
      nickname: c.nickname || t('topic.anonymousUser'),
      comment: c.comment,
      publishTime: c.publishTime || c.createTime || ''
    })) : []
  } catch (err) {
    if (isTemporaryFailure(err)) commentsFailed.value = true
  }
}

async function loadAll() {
  await loadDetail()
  if (item.value) {
    await loadComments()
  }
}

onMounted(loadAll)
</script>

<template>
  <div class="community-express-page pb-[60px]">
    <CommunityHeader landmark="kapok" :title="t('express.detail.title')" backTo="/express/home">
      <template v-if="item" #right><ReportButton module="express" :target-id="route.params.id" /></template>
    </CommunityHeader>

    <!-- 主体容器 -->
    <div class="p-4 pb-[60px]">
      <!-- 表白卡片 -->
      <AppLoadFailed v-if="detailFailed" class="mb-4" @retry="loadAll" />
      <div v-else-if="item" class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm overflow-hidden mb-4 animate-[community-slide-up_0.4s_ease_both]">
        <div class="px-5 pt-5 text-body leading-relaxed">
          <span class="border-b-2 text-[var(--c-text-2)]" :style="{ borderColor: getGenderColor(item.senderGender) }">{{ item.senderName }}</span>
          <span class="mx-2 text-[var(--c-kapok)]"><Heart :size="14" class="inline-block align-[-2px]" aria-hidden="true" /></span>
          <span class="border-b-2 text-[var(--c-text-2)]" :style="{ borderColor: getGenderColor(item.receiverGender) }">{{ item.receiverName }}</span>
        </div>

        <div class="display-serif break-words px-5 pb-4 pt-3 text-[22px] leading-relaxed text-[var(--c-text-1)]">
          {{ item.content }}
        </div>

        <div class="px-5 pb-4 text-callout text-[var(--c-text-2)]">
          {{ item.time || t('express.justNow') }}
        </div>

        <div class="flex border-t border-[var(--c-border)] py-2.5">
          <button
            type="button"
            class="flex-1 flex items-center justify-center gap-1.5 py-2.5 bg-transparent border-none border-r border-[var(--c-border)] text-sm cursor-pointer"
            :class="item.isLiked ? 'text-[var(--c-primary)] font-bold' : 'text-[var(--c-text-2)]'"
            @click.stop="handleLike"
          >
            <Heart :size="16" :fill="item.isLiked ? 'currentColor' : 'none'" aria-hidden="true" /> {{ item.likeCount || 0 }}
          </button>
          <button
            type="button"
            class="flex-1 flex items-center justify-center gap-1.5 py-2.5 bg-transparent border-none border-r border-[var(--c-border)] text-sm text-[var(--c-text-2)] cursor-pointer"
            :style="{ opacity: item.canGuess ? 1 : 0.4 }"
            @click.stop="handleGuess"
          >
            <CircleHelp :size="16" aria-hidden="true" /> {{ item.correctCount || 0 }}/{{ item.guessCount || 0 }}
          </button>
          <button
            type="button"
            class="flex-1 flex items-center justify-center gap-1.5 py-2.5 bg-transparent border-none text-sm text-[var(--c-text-2)] cursor-pointer"
            @click.stop
          >
            <MessageCircle :size="16" aria-hidden="true" /> {{ item.commentCount || 0 }}
          </button>
        </div>
      </div>

      <!-- 评论区 -->
      <div v-if="!detailFailed" class="ui-panel bg-[var(--c-surface)] rounded-xl shadow-sm p-4 mb-5">
        <h3 class="text-base font-medium text-[var(--c-text-1)] mb-4">{{ t('express.detail.commentList') }}</h3>
        <AppLoadFailed v-if="commentsFailed && comments.length === 0" @retry="loadComments" />
        <div v-else-if="comments.length === 0" class="text-center py-10 text-[var(--c-text-3)] text-sm">
          <p>{{ t('express.detail.commentEmpty') }}</p>
        </div>
        <div v-else class="flex flex-col gap-4">
          <div
            v-for="(comment, index) in comments"
            :key="comment.id || index"
            class="border-b border-[var(--c-border)] pb-4 last:border-b-0 last:pb-0"
          >
            <div class="flex items-center gap-2.5 mb-1">
              <span class="px-2 py-0.5 bg-[var(--c-bg)] text-[var(--c-text-1)] text-xs rounded">{{ t('express.detail.floor', { index: index + 1 }) }}</span>
              <span class="text-[var(--c-text-3)] text-xs">{{ comment.nickname }}</span>
            </div>
            <p class="mt-2.5 mb-1 pl-8 text-sm text-[var(--c-text-1)] leading-relaxed break-words">{{ comment.comment }}</p>
            <p class="text-right text-[var(--c-text-3)] text-xs">{{ comment.publishTime }}</p>
          </div>
        </div>
      </div>
    </div>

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

    <!-- 底部固定评论输入框 -->
    <div class="express-detail-commentbar fixed bottom-0 left-0 right-0 flex items-center px-4 py-2.5 bg-[var(--c-surface)] border-t border-[var(--c-border)] z-[500]">
      <input
        type="text"
        class="ui-control flex-1 h-9 px-3 border border-[var(--c-border)] rounded-lg text-sm outline-none text-[var(--c-text-1)] bg-[var(--c-bg)] focus:border-[var(--c-primary)]"
        :placeholder="t('express.detail.commentPlaceholder')"
        v-model="commentInput"
        @keyup.enter="submitComment"
      />
      <button
        type="button"
        class="express-submit ml-2.5 px-5 h-9 text-white border-none rounded-lg text-sm cursor-pointer transition-opacity duration-200 active:opacity-85 disabled:opacity-60 disabled:cursor-not-allowed"
        :disabled="submitting"
        @click="submitComment"
      >
        {{ submitting ? t('express.detail.sending') : t('express.detail.send') }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.community-express-page {
  --express-gender-male: color-mix(in srgb, var(--c-info) 72%, var(--c-primary));
  --express-gender-female: color-mix(in srgb, var(--c-danger) 42%, var(--c-primary));
}

.express-submit {
  background: var(--c-primary);
  color: var(--c-on-primary);
}

/* 桌面端评论栏变为 sticky 卡片后会伸到侧栏下方：与内容卡片左右对齐 */
@media (min-width: 768px) {
  .express-detail-commentbar {
    margin-left: 16px;
    margin-right: 16px;
  }
}
</style>
