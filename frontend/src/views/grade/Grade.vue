<script setup>
import { useLatestRequest } from '@/composables/useLatestRequest'
import { ChevronLeft } from 'lucide-vue-next'
import { computed, ref, onMounted, onUnmounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { getGrade, updateGradeCache } from '@/api/grade'
import { useToast } from '@/composables/useToast'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import AppCard from '@/components/ui/AppCard.vue'
import AppSkeleton from '@/components/ui/AppSkeleton.vue'
import {
  computeTermGradeSummary,
  createGradeActionSheetItems,
  createGradeTableHeaders,
  createGradeTermTabs,
  createGradeYearTabs
} from './gradeContent'

const DESKTOP_GRADES_MEDIA_QUERY = '(min-width: 1024px)'

const router = useRouter()
const { t } = useI18n()
const { success: toastSuccess, loading: showLoading, hideLoading } = useToast()

const activeYear = ref(0)
const activeTerm = ref('first')
const loading = ref(false)
const loadFailed = ref(false)
const gradeResult = ref(null)
const showActionSheet = ref(false)

const desktopMediaQuery =
  typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia(DESKTOP_GRADES_MEDIA_QUERY)
    : null
const isDesktopViewport = ref(Boolean(desktopMediaQuery?.matches))

const yearTabs = computed(() => createGradeYearTabs(t))
const termTabs = computed(() => createGradeTermTabs(t))
const tableHeaders = computed(() => createGradeTableHeaders(t))
const actionSheetItems = computed(() => createGradeActionSheetItems(t))

const activeTermData = computed(() => {
  if (!gradeResult.value) return null
  const isSecond = activeTerm.value === 'second'
  const gpa = isSecond ? gradeResult.value.secondTermGPA : gradeResult.value.firstTermGPA
  const list = (isSecond ? gradeResult.value.secondTermGradeList : gradeResult.value.firstTermGradeList) || []
  return {
    termKey: activeTerm.value,
    list,
    summary: computeTermGradeSummary(gpa, list)
  }
})

const latestRequest = useLatestRequest()

function handleDesktopViewportChange(event) {
  isDesktopViewport.value = event.matches
}

async function fetchGrade() {
  const task = latestRequest.begin()
  loading.value = true
  loadFailed.value = false
  gradeResult.value = null
  try {
    const res = await getGrade(activeYear.value, { signal: task.signal })
    if (!task.isCurrent()) return
    if (res && res.success) {
      // 没有成绩时后端成功返回空数据，显示空状态
      gradeResult.value = res.data ?? null
    } else {
      loadFailed.value = true
    }
  } catch (e) {
    // 报错 Toast 由 request.js 全局拦截器处理
    if (task.isCurrent()) loadFailed.value = true
  } finally {
    if (task.isCurrent()) loading.value = false
  }
}

function switchYear(year) {
  if (activeYear.value === year) return
  activeYear.value = year
  fetchGrade()
}

function switchTerm(term) {
  if (activeTerm.value === term) return
  activeTerm.value = term
}

function goBack() {
  router.back()
}

/** 显示更多菜单（与旧版 grade.js showOptionMenu 一致：管理缓存配置、更新缓存数据 + 取消） */
function showOptionMenu() {
  showActionSheet.value = true
}

function closeActionSheet() {
  showActionSheet.value = false
}

/** 管理缓存配置：跳转到隐私设置页 */
function onManageCache() {
  closeActionSheet()
  router.push('/user/privacy-setting')
}

/** 更新缓存数据：调用后端 /api/grade/update，成功后静默刷新当前学年成绩 */
async function handleUpdateCache() {
  closeActionSheet()
  showLoading(t('gradePage.syncLoading'))
  try {
    const res = await updateGradeCache()
    if (res && res.success) {
      hideLoading()
      toastSuccess(t('gradePage.updateSuccess'))
      await fetchGrade()
    }
  } catch (e) {
    // 错误文案（含测试账号受限）由全局拦截器统一提示
  } finally {
    hideLoading()
  }
}

function scoreColorClass(score) {
  const num = Number.parseFloat(score)
  if (Number.isNaN(num)) return 'text-[var(--c-text-1)]'
  if (num < 60) return 'text-[var(--c-danger)]'
  return 'text-[var(--c-text-1)]'
}

onMounted(() => {
  if (desktopMediaQuery) {
    isDesktopViewport.value = desktopMediaQuery.matches
    if (typeof desktopMediaQuery.addEventListener === 'function') {
      desktopMediaQuery.addEventListener('change', handleDesktopViewportChange)
    } else if (typeof desktopMediaQuery.addListener === 'function') {
      desktopMediaQuery.addListener(handleDesktopViewportChange)
    }
  }
  fetchGrade()
})

onUnmounted(() => {
  if (!desktopMediaQuery) return
  if (typeof desktopMediaQuery.removeEventListener === 'function') {
    desktopMediaQuery.removeEventListener('change', handleDesktopViewportChange)
  } else if (typeof desktopMediaQuery.removeListener === 'function') {
    desktopMediaQuery.removeListener(handleDesktopViewportChange)
  }
})
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <!-- Header bar -->
    <div class="subpage-bar">
      <button type="button" class="subpage-bar__back" @click="goBack">
        <ChevronLeft :size="18" aria-hidden="true" />
        <span>{{ t('common.back') }}</span>
      </button>
      <span class="subpage-bar__title">{{ t('gradePage.title') }}</span>
      <button type="button" class="subpage-bar__action" @click="showOptionMenu">{{ t('gradePage.moreAction') }}</button>
    </div>

    <!-- Year/term selector pills -->
    <div
      v-if="isDesktopViewport"
      class="grade-controls px-5 py-5"
    >
      <div class="flex flex-wrap gap-2">
        <button
          v-for="tab in yearTabs"
          :key="tab.value"
          type="button"
          @click="switchYear(tab.value)"
          :class="[ 'shrink-0 rounded-full px-4 py-1.5 text-sm font-medium transition-all whitespace-nowrap cursor-pointer', activeYear === tab.value ? 'bg-[var(--c-primary)] text-[var(--c-on-primary)]' : 'bg-[var(--c-surface)] text-[var(--c-text-2)] border border-[var(--c-border)] hover:text-[var(--c-text-1)]' ]"
        >
          {{ tab.label }}
        </button>
      </div>
      <div class="grade-term-switch" role="tablist" :aria-label="t('gradePage.title')">
        <button
          v-for="tab in termTabs"
          :key="tab.value"
          type="button"
          role="tab"
          :aria-selected="activeTerm === tab.value"
          @click="switchTerm(tab.value)"
          :class="[ 'grade-term-switch__item', { 'grade-term-switch__item--active': activeTerm === tab.value } ]"
        >
          {{ tab.label }}
        </button>
      </div>
    </div>

    <div v-else class="flex gap-2 px-5 py-4 overflow-x-auto no-scrollbar">
      <button
        v-for="tab in yearTabs"
        :key="tab.value"
        type="button"
        @click="switchYear(tab.value)"
        :class="[ 'shrink-0 rounded-full px-4 py-1.5 text-sm font-medium transition-all whitespace-nowrap', activeYear === tab.value ? 'bg-[var(--c-primary)] text-[var(--c-on-primary)]' : 'bg-[var(--c-surface)] text-[var(--c-text-2)] border border-[var(--c-border)]' ]"
      >
        {{ tab.label }}
      </button>
    </div>

    <AppLoadFailed v-if="loadFailed" @retry="fetchGrade" />

    <!-- Loading skeleton -->
    <div v-else-if="loading && isDesktopViewport" class="grade-desktop-layout px-5 pb-10">
      <div class="grade-desktop-grid">
        <section class="grade-summary-card">
          <AppSkeleton class="h-4 w-20" />
          <AppSkeleton class="mt-3 h-12 w-28" />
          <AppSkeleton class="mt-4 h-4 w-36" />
        </section>
        <AppCard>
          <div class="px-6 py-5 space-y-3">
            <AppSkeleton class="h-5 w-full" />
            <AppSkeleton class="h-9 w-full" />
            <AppSkeleton class="h-9 w-full" />
            <AppSkeleton class="h-9 w-full" />
          </div>
        </AppCard>
      </div>
    </div>

    <div v-else-if="loading" class="px-5 space-y-4">
      <AppCard>
        <div class="px-5 py-4 space-y-3">
          <AppSkeleton class="h-5 w-24 mx-auto" />
          <AppSkeleton class="h-4 w-40 mx-auto" />
          <div class="space-y-2 pt-2">
            <AppSkeleton class="h-8 w-full" />
            <AppSkeleton class="h-8 w-full" />
            <AppSkeleton class="h-8 w-full" />
            <AppSkeleton class="h-8 w-full" />
          </div>
        </div>
      </AppCard>
      <AppCard>
        <div class="px-5 py-4 space-y-3">
          <AppSkeleton class="h-5 w-24 mx-auto" />
          <AppSkeleton class="h-4 w-40 mx-auto" />
          <div class="space-y-2 pt-2">
            <AppSkeleton class="h-8 w-full" />
            <AppSkeleton class="h-8 w-full" />
            <AppSkeleton class="h-8 w-full" />
          </div>
        </div>
      </AppCard>
    </div>

    <!-- Grade data -->
    <template v-else-if="gradeResult">
      <!-- Desktop (>= 1024px): narrow summary card on left, course table on right -->
      <div v-if="isDesktopViewport && activeTermData" class="grade-desktop-layout px-5 pb-10">
        <div class="grade-desktop-grid">
          <section class="grade-summary-card" :aria-label="t('gradePage.summary.termGpa')">
            <p class="grade-summary-card__label">{{ t('gradePage.summary.termGpa') }}</p>
            <p class="grade-summary-card__gpa editorial-serif tabular-num">{{ activeTermData.summary.gpaDisplay }}</p>
            <p class="grade-summary-card__stats tabular-num">
              {{ t('gradePage.summary.stats', { credits: activeTermData.summary.totalCreditsDisplay, count: activeTermData.summary.courseCount }, activeTermData.summary.courseCount) }}
            </p>
          </section>

          <AppCard class="grade-table-card">
            <template v-if="activeTermData.list.length > 0">
              <div class="grade-desktop-table__head">
                <span>{{ tableHeaders.course }}</span>
                <span class="text-center">{{ tableHeaders.credit }}</span>
                <span class="text-right">{{ tableHeaders.score }}</span>
              </div>
              <div
                v-for="(item, index) in activeTermData.list"
                :key="activeTermData.termKey + '-' + index"
                class="grade-desktop-table__row"
              >
                <div class="min-w-0">
                  <span class="font-semibold text-[var(--c-text-1)]">{{ item.gradeName }}</span>
                  <span
                    v-if="item.gradeType"
                    class="ml-1.5 inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-[var(--c-fill-2)] text-[var(--c-text-2)]"
                  >{{ item.gradeType }}</span>
                </div>
                <span class="tabular-num text-center text-sm text-[var(--c-text-2)]">{{ item.gradeCredit }}</span>
                <span
                  :class="['tabular-num text-right font-semibold text-base', scoreColorClass(item.gradeScore)]"
                  style="font-family: var(--font-mono, ui-monospace, monospace)"
                >{{ item.gradeScore }}</span>
              </div>
            </template>
            <div v-else class="px-6 py-12 text-center text-sm text-[var(--c-text-3)]">{{ t('gradePage.empty') }}</div>
          </AppCard>
        </div>
      </div>

      <!-- Mobile (< 1024px): stacked term cards unchanged -->
      <div v-else class="px-5 space-y-4 pb-8">
        <!-- 第一学期 -->
        <AppCard>
          <template #header>
            <div class="flex items-center justify-between w-full">
              <span class="text-sm font-semibold text-[var(--c-text-1)]">{{ t('gradePage.term.first') }}</span>
              <span class="tabular-num font-mono text-xs text-[var(--c-text-2)]">
                GPA: {{ gradeResult.firstTermGPA != null ? gradeResult.firstTermGPA : '—' }}
              </span>
            </div>
          </template>

          <template v-if="(gradeResult.firstTermGradeList || []).length > 0">
            <!-- Table header -->
            <div class="grid grid-cols-[1fr_56px_64px] text-[11px] font-semibold uppercase tracking-wide text-[var(--c-text-3)] bg-[var(--c-bg)] px-5 py-2.5 border-b border-[var(--c-divider)]">
              <span>{{ tableHeaders.course }}</span>
              <span class="text-center">{{ tableHeaders.credit }}</span>
              <span class="text-right">{{ tableHeaders.score }}</span>
            </div>
            <!-- Table rows -->
            <div
              v-for="(item, index) in gradeResult.firstTermGradeList"
              :key="'1-' + index"
              class="grid grid-cols-[1fr_56px_64px] items-center px-5 py-3 text-sm border-b border-[var(--c-divider)] last:border-b-0"
            >
              <div>
                <span class="font-semibold text-[var(--c-text-1)]">{{ item.gradeName }}</span>
                <span
                  v-if="item.gradeType"
                  class="ml-1.5 inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-[var(--c-fill-2)] text-[var(--c-text-2)]"
                >{{ item.gradeType }}</span>
              </div>
              <span class="tabular-num text-center text-xs text-[var(--c-text-3)]">{{ item.gradeCredit }}</span>
              <span
                :class="['tabular-num text-right font-semibold text-base', scoreColorClass(item.gradeScore)]"
                style="font-family: var(--font-mono, ui-monospace, monospace)"
              >{{ item.gradeScore }}</span>
            </div>
          </template>
          <div v-else class="px-5 py-8 text-center text-sm text-[var(--c-text-3)]">{{ t('gradePage.empty') }}</div>
        </AppCard>

        <!-- 第二学期 -->
        <AppCard>
          <template #header>
            <div class="flex items-center justify-between w-full">
              <span class="text-sm font-semibold text-[var(--c-text-1)]">{{ t('gradePage.term.second') }}</span>
              <span class="tabular-num font-mono text-xs text-[var(--c-text-2)]">
                GPA: {{ gradeResult.secondTermGPA != null ? gradeResult.secondTermGPA : '—' }}
              </span>
            </div>
          </template>

          <template v-if="(gradeResult.secondTermGradeList || []).length > 0">
            <!-- Table header -->
            <div class="grid grid-cols-[1fr_56px_64px] text-[11px] font-semibold uppercase tracking-wide text-[var(--c-text-3)] bg-[var(--c-bg)] px-5 py-2.5 border-b border-[var(--c-divider)]">
              <span>{{ tableHeaders.course }}</span>
              <span class="text-center">{{ tableHeaders.credit }}</span>
              <span class="text-right">{{ tableHeaders.score }}</span>
            </div>
            <!-- Table rows -->
            <div
              v-for="(item, index) in gradeResult.secondTermGradeList"
              :key="'2-' + index"
              class="grid grid-cols-[1fr_56px_64px] items-center px-5 py-3 text-sm border-b border-[var(--c-divider)] last:border-b-0"
            >
              <div>
                <span class="font-semibold text-[var(--c-text-1)]">{{ item.gradeName }}</span>
                <span
                  v-if="item.gradeType"
                  class="ml-1.5 inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-[var(--c-fill-2)] text-[var(--c-text-2)]"
                >{{ item.gradeType }}</span>
              </div>
              <span class="tabular-num text-center text-xs text-[var(--c-text-3)]">{{ item.gradeCredit }}</span>
              <span
                :class="['tabular-num text-right font-semibold text-base', scoreColorClass(item.gradeScore)]"
                style="font-family: var(--font-mono, ui-monospace, monospace)"
              >{{ item.gradeScore }}</span>
            </div>
          </template>
          <div v-else class="px-5 py-8 text-center text-sm text-[var(--c-text-3)]">{{ t('gradePage.empty') }}</div>
        </AppCard>
      </div>
    </template>

    <!-- Empty state (not loading, no data) -->
    <AppEmpty v-else category="study" :title="t('gradePage.empty')" />

    <!-- Action Sheet (bottom drawer) -->
    <Teleport to="body">
      <Transition name="fade">
        <div
          v-if="showActionSheet"
          class="ui-scrim fixed inset-0 z-50 bg-black/40"
          @click="closeActionSheet"
        />
      </Transition>
      <Transition name="slide-up">
        <div
          v-if="showActionSheet"
          class="ui-modal fixed bottom-0 left-0 right-0 z-50 pb-[env(safe-area-inset-bottom)] bg-[var(--c-surface)] rounded-t-2xl"
        >
          <div class="flex flex-col">
            <button
              @click="onManageCache"
              class="px-5 py-4 text-sm font-medium text-[var(--c-text-1)] text-center border-b border-[var(--c-border-light)] active:bg-[var(--c-bg)] transition"
            >{{ actionSheetItems.manageCache }}</button>
            <button
              @click="handleUpdateCache"
              class="px-5 py-4 text-sm font-medium text-[var(--c-text-1)] text-center border-b border-[var(--c-border-light)] active:bg-[var(--c-bg)] transition"
            >{{ actionSheetItems.updateCache }}</button>
          </div>
          <div class="mt-2 border-t border-[var(--c-border)]">
            <button
              @click="closeActionSheet"
              class="w-full px-5 py-4 text-sm font-medium text-[var(--c-danger)] text-center active:bg-[var(--c-bg)] transition"
            >{{ actionSheetItems.cancel }}</button>
          </div>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<style>
/* Action sheet transitions */
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.25s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
.slide-up-enter-active,
.slide-up-leave-active {
  transition: transform 0.3s cubic-bezier(0.32, 0.72, 0, 1);
}
.slide-up-enter-from,
.slide-up-leave-to {
  transform: translateY(100%);
}

/* Hide scrollbar for pill container */
.no-scrollbar::-webkit-scrollbar {
  display: none;
}
.no-scrollbar {
  -ms-overflow-style: none;
  scrollbar-width: none;
}
</style>

<style scoped>
.grade-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.grade-term-switch {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px;
  border: 1px solid var(--c-border);
  border-radius: 999px;
  background: var(--c-surface);
}

.grade-term-switch__item {
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--c-text-2);
  cursor: pointer;
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  padding: 5px 14px;
  white-space: nowrap;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.grade-term-switch__item:hover {
  color: var(--c-text-1);
}

.grade-term-switch__item--active {
  background: var(--c-primary-soft);
  color: var(--c-primary);
  font-weight: 600;
}

.grade-desktop-grid {
  display: grid;
  grid-template-columns: clamp(228px, 28%, 272px) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.grade-summary-card {
  position: sticky;
  top: 84px;
  min-height: 196px;
  padding: 24px 22px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-surface);
}

.grade-summary-card__label {
  margin: 0;
  color: var(--c-text-2);
  font-size: 13px;
  font-weight: 500;
}

.grade-summary-card__gpa {
  margin: 8px 0 12px;
  color: var(--c-primary);
  font-size: 46px;
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.02em;
}

.grade-summary-card__stats {
  margin: 0;
  color: var(--c-text-2);
  font-size: 13px;
  line-height: 1.5;
}

.grade-desktop-table__head {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 80px 88px;
  align-items: center;
  padding: 13px 24px;
  border-bottom: 1px solid var(--c-divider);
  color: var(--c-text-3);
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.grade-desktop-table__row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 80px 88px;
  align-items: center;
  padding: 15px 24px;
  border-bottom: 1px solid var(--c-divider);
  font-size: 15px;
  transition: background-color 0.15s ease;
}

.grade-desktop-table__row:last-child {
  border-bottom: 0;
}

.grade-desktop-table__row:hover {
  background: var(--c-surface-hover);
}
</style>
