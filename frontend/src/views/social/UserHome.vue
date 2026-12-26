<template>
  <div class="social-page space-y-4">
    <AppLoading v-if="loading" :label="$t('common.loading')" />
    <template v-else-if="user">
      <div class="social-profile-summary">
        <div class="flex items-center gap-3">
          <AuthAvatar :url="user.avatarUrl" :alt="user.nickname" img-class="w-16 h-16 shrink-0 rounded-full" :placeholder="user.nickname?.slice(0, 1) || '?'" />
          <div class="min-w-0 break-words text-xl font-semibold text-[var(--c-text-primary)]">{{ user.nickname }}</div>
        </div>
        <p class="text-sm text-[var(--c-text-tertiary)] mt-2 whitespace-pre-wrap">{{ user.introduction || $t('social.noIntro') }}</p>
        <div
          v-if="user.major || user.enrollment || user.location || user.hometown || user.age !== null && user.age !== undefined"
          class="flex flex-wrap gap-2 mt-3"
        >
          <span v-if="user.major" class="px-2.5 py-1 rounded-full text-xs bg-[var(--c-surface-sunken)] text-[var(--c-text-secondary)]">
            {{ user.major }}
          </span>
          <span v-if="user.enrollment" class="px-2.5 py-1 rounded-full text-xs bg-[var(--c-surface-sunken)] text-[var(--c-text-secondary)]">
            {{ user.enrollment }}
          </span>
          <span v-if="user.location" class="px-2.5 py-1 rounded-full text-xs bg-[var(--c-surface-sunken)] text-[var(--c-text-secondary)]">
            {{ user.location }}
          </span>
          <span v-if="user.hometown" class="px-2.5 py-1 rounded-full text-xs bg-[var(--c-surface-sunken)] text-[var(--c-text-secondary)]">
            {{ user.hometown }}
          </span>
          <span v-if="user.age !== null && user.age !== undefined" class="px-2.5 py-1 rounded-full text-xs bg-[var(--c-surface-sunken)] text-[var(--c-text-secondary)]">
            {{ user.age }}
          </span>
        </div>
        <div class="social-profile-stats">
          <RouterLink :to="`/social/users/${user.id}/relationships?kind=following`" >
            <div class="social-stat-number">{{ user.followingCount }}</div>
            <div class="social-stat-label">{{ $t('social.following') }}</div>
          </RouterLink>
          <RouterLink :to="`/social/users/${user.id}/relationships?kind=followers`" >
            <div class="social-stat-number">{{ user.followerCount }}</div>
            <div class="social-stat-label">{{ $t('social.followers') }}</div>
          </RouterLink>
          <RouterLink :to="`/social/users/${user.id}/relationships?kind=friends`" >
            <div class="social-stat-number">{{ user.friendCount }}</div>
            <div class="social-stat-label">{{ $t('social.friends') }}</div>
          </RouterLink>
        </div>
      </div>

      <div v-if="user.relationship !== 'SELF'" class="flex flex-wrap gap-2">
        <button
          v-if="user.relationship === 'NONE' || user.relationship === 'FOLLOWED_BY'"
          type="button"
          class="min-h-11 px-4 py-2 rounded-lg social-primary text-white text-sm"
          @click="doFollow"
        >{{ $t('social.follow') }}</button>
        <button
          v-else
          type="button"
          class="min-h-11 px-4 py-2 rounded-lg border border-[var(--c-border)] text-sm"
          @click="doUnfollow"
        >{{ $t('social.unfollow') }}</button>
        <button
          v-if="user.canMessage"
          type="button"
          class="min-h-11 px-4 py-2 rounded-lg social-primary text-white text-sm"
          @click="openChat"
        >{{ $t('social.message') }}</button>
        <button
          type="button"
          class="min-h-11 px-4 py-2 rounded-lg border border-[var(--c-border)] text-sm"
          @click="toggleBlock"
        >{{ user.blockedByMe ? $t('social.unblock') : $t('social.block') }}</button>
        <ReportButton class="ml-2" module="social" :target-id="user.id" />
      </div>
      <p v-if="!user.canMessage && user.relationship !== 'SELF'" class="text-xs text-[var(--c-text-tertiary)]">
        {{ $t('social.cannotMessage') }}
      </p>
    </template>
    <AppLoadFailed v-else-if="loadFailed" @retry="load" />
    <AppEmpty v-else category="no-results" :title="$t('social.userNotFound')" />
  </div>
</template>

<script setup>
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { isTemporaryFailure } from '@/utils/loadError'
import { ref, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  fetchSocialUser, followUser, unfollowUser, blockUser, unblockUser, createConversation
} from '../../api/social.js'
import { useSocialRealtime } from '../../composables/useSocialRealtime.js'
import ReportButton from '../../components/community/ReportButton.vue'
import AuthAvatar from '../../components/social/AuthAvatar.vue'

const route = useRoute()
const router = useRouter()
const user = ref(null)
const loading = ref(true)
const loadFailed = ref(false)
const { onEvent, ensureConnected } = useSocialRealtime()
let dispose = null
let alive = true
let loadEpoch = 0

async function load() {
  const epoch = ++loadEpoch
  loading.value = true
  loadFailed.value = false
  try {
    const res = await fetchSocialUser(route.params.id)
    if (!alive || epoch !== loadEpoch) return
    user.value = res?.data || null
  } catch (e) {
    if (alive && epoch === loadEpoch) {
      // 临时失败时保留同一用户已显示的资料；对方不可见（例如互相拉黑后返回 404）或换了用户时清空。
      const temporary = isTemporaryFailure(e)
      if (!temporary || String(user.value?.id) !== String(route.params.id)) user.value = null
      if (temporary) loadFailed.value = true
    }
  } finally {
    if (alive && epoch === loadEpoch) loading.value = false
  }
}

async function doFollow() {
  const res = await followUser(route.params.id)
  user.value = res?.data || user.value
}

async function doUnfollow() {
  const res = await unfollowUser(route.params.id)
  user.value = res?.data || user.value
}

async function toggleBlock() {
  if (user.value?.blockedByMe) {
    await unblockUser(route.params.id)
  } else {
    await blockUser(route.params.id)
  }
  await load()
}

async function openChat() {
  const res = await createConversation(route.params.id)
  const id = res?.data?.id
  if (id) router.push(`/social/chat/${id}`)
}

onMounted(() => {
  ensureConnected()
  dispose = onEvent((evt) => {
    if (alive && evt?.type === 'social.changed') load()
  })
  load()
})

watch(() => route.params.id, load)
onUnmounted(() => { alive = false; loadEpoch += 1; dispose?.() })
</script>
