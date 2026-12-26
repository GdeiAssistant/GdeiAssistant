<script setup>
import { Heart, MessageCircle } from 'lucide-vue-next'
import { DEFAULT_AVATAR } from '@/components/scenery/scenery.js'
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { isTemporaryFailure } from '@/utils/loadError'
import { getPhotographById, postPhotographByIdComment, postPhotographByIdLike } from "../../api/photographEndpoints.js"

import { ref, onMounted, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import CommunityHeader from '../../components/community/CommunityHeader.vue'
import ReportButton from '../../components/community/ReportButton.vue'
import AuthAvatar from '../../components/social/AuthAvatar.vue'
import { getPhotographCopy } from './photographContent'

const route = useRoute()
const router = useRouter()
const { t, locale } = useI18n()
const copy = computed(() => getPhotographCopy(locale.value))

const work = ref(null)
const loading = ref(true)
const loadFailed = ref(false)
const dialogVisible = ref(false)
const dialogMessage = ref('')
const images = ref([])
const currentIndex = ref(0)
const newComment = ref('')

const showDialog = (msg) => {
  dialogMessage.value = msg
  dialogVisible.value = true
}

const loadDetail = async () => {
  try {
    loading.value = true
    loadFailed.value = false
    const res = await getPhotographById(route.params.id)
    const data = res?.data
    if (data && res.success !== false) {
      work.value = {
        id: data.id,
        title: data.title,
        content: data.content,
        description: data.content,
        count: data.count,
        photoCount: data.count,
        createTime: data.createTime,
        time: data.createTime,
        likeCount: data.likeCount ?? 0,
        commentCount: data.commentCount ?? 0,
        isLiked: data.liked === true,
        authorId: data.authorId || null,
        authorName: data.username || copy.value.anonymousAuthor,
        photographCommentList: data.photographCommentList || [],
        comments: (data.photographCommentList || []).map((c) => ({
          id: c.commentId,
          author: c.nickname || copy.value.anonymousUser,
          avatar: DEFAULT_AVATAR,
          text: c.comment,
          time: c.createTime || ''
        }))
      }
      images.value = data.imageUrls && data.imageUrls.length ? data.imageUrls : (data.firstImageUrl ? [data.firstImageUrl] : [])
    } else {
      work.value = null
    }
  } catch (e) {
    work.value = null
    if (isTemporaryFailure(e)) loadFailed.value = true
  } finally {
    loading.value = false
  }
}

const goBack = () => {
  router.back()
}

const onCarouselScroll = (e) => {
  const el = e.target
  if (!el) return
  const idx = Math.round(el.scrollLeft / el.clientWidth)
  currentIndex.value = idx
}

const submitComment = () => {
  if (!newComment.value.trim()) {
    showDialog(copy.value.emptyComment)
    return
  }
  if (newComment.value.trim().length > 50) {
    showDialog(copy.value.commentTooLong)
    return
  }
  postPhotographByIdComment(route.params.id, null, { params: { comment: newComment.value.trim() } }).then(() => {
    if (!work.value.comments) work.value.comments = []
    work.value.comments.unshift({
      id: Date.now(),
      author: copy.value.selfAuthor,
      avatar: DEFAULT_AVATAR,
      text: newComment.value.trim(),
      time: new Date().toLocaleString(locale.value || 'zh-CN')
    })
    work.value.commentCount = (work.value.commentCount || 0) + 1
    newComment.value = ''
  }).catch(() => {})
}

const toggleLike = () => {
  if (!work.value || work.value.isLiked) return
  postPhotographByIdLike(work.value.id).then(() => {
    work.value.isLiked = true
    work.value.likeCount++
  })
}

onMounted(async () => {
  await loadDetail()
})
</script>

<template>
  <div class="photograph-detail min-h-screen">
    <CommunityHeader landmark="chenjiaci" :title="copy.detailTitle" @back="goBack" :backTo="''" :showBack="true">
      <template v-if="work" #right><ReportButton module="photograph" :target-id="route.params.id" /></template>
    </CommunityHeader>

    <!-- Loading -->
    <AppLoading v-if="loading" :label="t('common.loading')" class="py-16" />

    <AppLoadFailed v-else-if="loadFailed" class="mt-4" @retry="loadDetail" />
    <div v-else-if="work" class="pb-20">
      <!-- Carousel -->
      <div class="overflow-x-auto snap-x snap-mandatory" style="-webkit-overflow-scrolling: touch;" @scroll.passive="onCarouselScroll">
        <div class="flex">
          <div v-for="(img, index) in images" :key="index" class="flex-none w-full snap-center">
            <img :src="img" :alt="work.title" class="w-full max-w-[600px] block mx-auto" />
          </div>
        </div>
      </div>
      <!-- Dots -->
      <div class="flex justify-center my-2">
        <span
          v-for="(img, index) in images"
          :key="index"
          class="w-1.5 h-1.5 rounded-full mx-[3px] transition-colors"
          :class="index === currentIndex ? 'bg-[var(--c-primary)]' : 'bg-[var(--c-divider)]'"
        ></span>
      </div>

      <!-- Info card -->
      <div class="ui-panel community-photograph-detail-card mx-4 mt-3 p-5 bg-[var(--c-surface)] rounded-xl shadow-sm animate-[slide-up_0.4s_ease_both]" style="animation-delay: 0.1s;">
        <h2 class="text-2xl font-semibold text-[var(--c-text-1)] m-0 mb-3">{{ work.title }}</h2>
        <div class="flex items-center justify-between mb-2">
          <button
            v-if="work.authorId"
            type="button"
            class="flex items-center bg-transparent border-0 p-0 cursor-pointer"
            @click="router.push(`/social/users/${work.authorId}`)"
          >
            <AuthAvatar
              :url="`/api/social/users/${work.authorId}/avatar`"
              :alt="work.authorName"
              img-class="w-8 h-8 rounded-full mr-2"
            />
            <span class="text-base text-[var(--c-primary)]">{{ work.authorName }}</span>
          </button>
          <div v-else class="flex items-center">
            <img class="w-8 h-8 rounded-full mr-2" :src="DEFAULT_AVATAR" :alt="copy.authorAvatarAlt" />
            <span class="text-base text-[var(--c-text-2)]">{{ work.authorName || copy.anonymousAuthor }}</span>
          </div>
        </div>
        <p class="text-sm text-[var(--c-text-3)] mb-3">{{ work.time || work.createTime }}</p>
        <p class="text-base text-[var(--c-text-1)] leading-relaxed">{{ work.description || work.content }}</p>

        <!-- Action buttons -->
        <div class="py-3">
          <div class="photograph-metrics">
            <button type="button" :class="{ 'photograph-metrics--on': work.isLiked }" :aria-pressed="Boolean(work.isLiked)" @click.stop="toggleLike">
              <Heart :size="18" :fill="work.isLiked ? 'currentColor' : 'none'" aria-hidden="true" />{{ copy.formatLikeMetric(work.likeCount ?? work.likes ?? 0) }}
            </button>
            <span><MessageCircle :size="18" aria-hidden="true" />{{ copy.formatCommentMetric(work.commentCount || (work.comments ? work.comments.length : 0)) }}</span>
          </div>
        </div>

        <!-- Comments -->
        <div class="mt-3 border-t border-[var(--c-border)] pt-3" v-if="work.comments && work.comments.length">
          <div v-for="comment in work.comments" :key="comment.id" class="flex items-start mb-3">
            <img class="w-8 h-8 rounded-full mr-2 shrink-0" :src="comment.avatar" :alt="copy.commentAvatarAlt" />
            <div class="community-photograph-comment-bubble bg-[var(--c-bg)] rounded-lg px-3 py-2 relative max-w-[80%] before:content-[''] before:absolute before:-left-1.5 before:top-2.5 before:border-[6px] before:border-solid before:border-transparent before:border-r-[var(--c-bg)]">
              <p class="m-0 text-sm font-semibold text-[var(--c-text-2)]">{{ comment.author }}</p>
              <p class="my-0.5 text-base text-[var(--c-text-1)]">{{ comment.text }}</p>
              <p class="m-0 text-xs text-[var(--c-text-3)]">{{ comment.time }}</p>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- Comment input bar -->
    <div class="community-photograph-commentbar fixed bottom-0 left-0 right-0 flex items-center px-3 py-2 bg-[var(--c-card)] border-t border-[var(--c-border)] shadow-sm z-50">
      <input
        v-model="newComment"
        type="text"
        :placeholder="copy.commentPlaceholder"
        @keyup.enter="submitComment"
        class="ui-control community-photograph-commentbar__input flex-1 border border-[var(--c-divider)] rounded-lg px-3 py-2 text-base mr-2 text-[var(--c-text-1)] transition-colors focus:outline-none focus:border-[var(--c-primary)]"
      />
      <button type="button" @click="submitComment" class="community-photograph-action px-4 py-2 border-none rounded-lg text-white text-base font-medium cursor-pointer transition-opacity active:opacity-85">{{ copy.sendAction }}</button>
    </div>

    <!-- Dialog -->
    <div v-if="dialogVisible">
      <div class="ui-scrim fixed inset-0 bg-black/50 z-[1000]" @click="dialogVisible = false"></div>
      <div class="ui-modal fixed top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-[280px] bg-[var(--c-surface)] rounded-xl overflow-hidden z-[1001] shadow-lg">
        <div class="text-center font-bold text-base py-4 text-[var(--c-text-1)]">{{ t('common.hint') }}</div>
        <div class="px-6 pb-4 text-center text-sm text-[var(--c-text-2)] leading-relaxed">{{ dialogMessage }}</div>
        <div class="border-t border-[var(--c-border)] flex">
          <a href="javascript:" class="flex-1 text-center py-3 text-[var(--c-primary)] font-medium no-underline" @click="dialogVisible = false">{{ t('common.confirm') }}</a>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.community-photograph-action { background: var(--c-primary); color: var(--c-on-primary) !important; }
.photograph-metrics { display: flex; gap: 24px; color: var(--c-text-2); font-size: 15px; }
.photograph-metrics > * { display: inline-flex; min-height: 44px; align-items: center; gap: 8px; padding: 0; border: 0; background: none; color: inherit; font-size: inherit; }
.photograph-metrics > button { cursor: pointer; }
.photograph-metrics .photograph-metrics--on { color: var(--c-kapok); }

.community-photograph-detail-card {
  border: 1px solid var(--c-border);
  box-shadow: none;
}

.community-photograph-comment-bubble {
  box-shadow: none;
}

.community-photograph-commentbar {
}

/* 移动端社区底部 tabbar（fixed, z 500）会盖住评论栏：把评论栏抬到 tabbar 上方并给内容留出空间 */
@media (max-width: 767px) {
  .community-photograph-commentbar {
    bottom: calc(57px + env(safe-area-inset-bottom, 0px));
  }

  .photograph-detail {
    padding-bottom: 64px;
  }
}

.community-photograph-commentbar__input {
  background: color-mix(in srgb, var(--c-primary) 4%, var(--c-surface));
}
</style>
