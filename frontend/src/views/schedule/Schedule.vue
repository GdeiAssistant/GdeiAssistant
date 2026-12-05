<script setup>
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { ChevronDown, ChevronLeft } from 'lucide-vue-next'
import { ref, computed, onMounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { getSchedule, updateScheduleCache, addCustomSchedule, deleteCustomSchedule } from '@/api/schedule'
import { useToast } from '@/composables/useToast'
import {
  createScheduleDayLabels,
  createScheduleDayOptions,
  createScheduleLengthOptions,
  createScheduleMessages,
  createSectionOptions,
  createWeekOptions
} from './scheduleContent'
import { blockGridRow, periodGridRow, SCHEDULE_GRID_ROWS, LUNCH_BAND_ROW, DINNER_BAND_ROW } from './courseColors'
import { campusWeekDayNumbers, roomPlate, sectionLabel, todayColumn } from '../homeToday'

const router = useRouter()
const { t } = useI18n()
const { success: toastSuccess, error: toastError, loading: toastLoading, hideLoading } = useToast()

const loading = ref(false)
const loadFailed = ref(false)
const scheduleResult = ref(null)
const currentWeek = ref(1)
// 服务端返回的真实当前周，用作课表日期数字的锚点。
const serverWeek = ref(null)
// 用户选周前不传周次，由后端返回当前教学周
let selectedWeek = null
const showActionSheet = ref(false)
const showCourseDetail = ref(false)
const selectedCourse = ref(null)

// 添加自定义课程弹窗
const showAddCustomDialog = ref(false)
const addCustomSubmitting = ref(false)
const addCustomForm = ref({
  scheduleName: '',
  scheduleLocation: '',
  dayOfWeek: 1,      // 1-7，对应周一到周日
  startSection: 1,   // 1-10，对应第1到第10节
  scheduleLength: 1,
  minScheduleWeek: 1,
  maxScheduleWeek: 20
})

const dayLabels = computed(() => createScheduleDayLabels(t))
const dayOptions = computed(() => createScheduleDayOptions(t))
const weekPickerOptions = computed(() => createWeekOptions(t))
const weekOptions = computed(() => createWeekOptions(t))
const sectionOptions = computed(() => createSectionOptions(t))
const lengthOptions = computed(() => createScheduleLengthOptions(addCustomForm.value.startSection, t))
const scheduleMessages = computed(() => createScheduleMessages(t))

// 开始节数变化时，若当前占用节数超出当天剩余节数，自动重置为合法最大值
watch(
  () => addCustomForm.value.startSection,
  (newStart) => {
    const maxLen = Math.min(5, 11 - (newStart || 1))
    if (addCustomForm.value.scheduleLength > maxLen) {
      addCustomForm.value.scheduleLength = maxLen
    }
  }
)

const showWeekPicker = ref(false)

// 今日索引按北京时间计算（0=周一 … 6=周日），避免浏览器时区在跨日时选错列。
const todayIndex = computed(() => todayColumn(new Date()))
// 日期和"今天"都依赖服务端返回的当前周；锚点未知时（例如首个请求被提前切换的周次取消）不显示，避免把本周日期配到别的周。
const dayDateNumbers = computed(() => (serverWeek.value == null
  ? Array(7).fill('')
  : campusWeekDayNumbers(new Date(), currentWeek.value - serverWeek.value)))
const isCurrentWeek = computed(() => serverWeek.value != null && currentWeek.value === serverWeek.value)
const mobileDay = ref(todayColumn(new Date()))

// 仅当 currentWeek 在 [minScheduleWeek, maxScheduleWeek] 内时显示该课程
const filteredList = computed(() => {
  if (!scheduleResult.value || !scheduleResult.value.scheduleList) return []
  const week = currentWeek.value
  return scheduleResult.value.scheduleList.filter(
    (s) => s.minScheduleWeek != null && s.maxScheduleWeek != null && week >= s.minScheduleWeek && week <= s.maxScheduleWeek
  )
})

// 无课周（如第 19、20 周）时显示空状态
const showEmptyState = computed(() => {
  return !!scheduleResult.value && filteredList.value.length === 0
})

function courseColumn(course) {
  return course.column != null ? course.column : (course.position || 0) % 7
}

function courseRow(course) {
  return course.row != null ? course.row : Math.floor((course.position || 0) / 7)
}

function getCourseStyle(course) {
  return {
    gridColumn: courseColumn(course) + 2,
    gridRow: blockGridRow(courseRow(course), course.scheduleLength || 1)
  }
}

const sectionRows = computed(() => Array.from({ length: 6 }, (_, index) => ({
  start: index * 2,
  label: t('schedule.sectionRange', { start: index * 2 + 1, end: index * 2 + 2 })
})))

function hasClassesOn(column) {
  return filteredList.value.some((course) => courseColumn(course) === column)
}

const selectedDayCourses = computed(() => filteredList.value
  .filter((course) => courseColumn(course) === mobileDay.value)
  .sort((a, b) => courseRow(a) - courseRow(b)))

function selectMobileDay(index) {
  mobileDay.value = index
}

const latestRequest = useLatestRequest()

async function fetchSchedule() {
  const task = latestRequest.begin()
  loading.value = true
  loadFailed.value = false
  scheduleResult.value = null
  try {
    const res = await getSchedule(selectedWeek, { signal: task.signal })
    if (!task.isCurrent()) return
    if (res && res.success && res.data) {
      scheduleResult.value = res.data
      // 只有未指定周次的首次请求才代表服务端当前周。
      if (selectedWeek == null && res.data.week != null) serverWeek.value = res.data.week
      currentWeek.value = res.data.week != null ? res.data.week : currentWeek.value
    } else {
      loadFailed.value = true
    }
  } catch (error) {
    // The request layer reports current failures; cancellation is silent.
    if (task.isCurrent()) loadFailed.value = true
  } finally {
    if (task.isCurrent()) loading.value = false
  }
}

function openWeekPicker() {
  showWeekPicker.value = true
}

function closeWeekPicker() {
  showWeekPicker.value = false
}

function selectWeek(weekValue) {
  selectedWeek = weekValue
  currentWeek.value = weekValue
  closeWeekPicker()
  fetchSchedule()
}

function showOptionMenu() {
  showActionSheet.value = true
}

function closeActionSheet() {
  showActionSheet.value = false
}

function onManageCache() {
  closeActionSheet()
  router.push('/user/privacy-setting')
}

async function onRefreshSchedule() {
  closeActionSheet()
  toastLoading(scheduleMessages.value.syncLoading)
  try {
    const res = await updateScheduleCache()
    if (res && res.success) {
      hideLoading()
      toastSuccess(scheduleMessages.value.syncSuccess)
      await fetchSchedule()
    }
  } catch (e) {
    hideLoading()
    // 错误文案（含测试账号受限）由全局拦截器统一提示
  } finally {
    hideLoading()
  }
}

function onAddCustomCourse() {
  closeActionSheet()
  addCustomForm.value = {
    scheduleName: '',
    scheduleLocation: '',
    dayOfWeek: 1,
    startSection: 1,
    scheduleLength: 1,
    minScheduleWeek: currentWeek.value,
    maxScheduleWeek: currentWeek.value
  }
  showAddCustomDialog.value = true
}

function closeAddCustomDialog() {
  if (!addCustomSubmitting.value) showAddCustomDialog.value = false
}

async function submitAddCustom() {
  const f = addCustomForm.value
  const name = (f.scheduleName || '').trim()
  const location = (f.scheduleLocation || '').trim()
  if (!name) {
    toastError(scheduleMessages.value.nameRequired)
    return
  }
  if (!location) {
    toastError(scheduleMessages.value.locationRequired)
    return
  }

  const dayOfWeek = Math.max(1, Math.min(7, parseInt(f.dayOfWeek, 10) || 1))
  const startSection = Math.max(1, Math.min(10, parseInt(f.startSection, 10) || 1))
  const row = startSection - 1
  const column = dayOfWeek - 1
  const position = row * 7 + column

  const scheduleLength = Math.max(1, Math.min(5, parseInt(f.scheduleLength, 10) || 1))
  const minWeek = Math.max(1, Math.min(20, parseInt(f.minScheduleWeek, 10) || 1))
  const maxWeek = Math.max(1, Math.min(20, parseInt(f.maxScheduleWeek, 10) || 1))
  if (minWeek > maxWeek) {
    toastError(scheduleMessages.value.invalidWeekRange)
    return
  }
  if (startSection + scheduleLength - 1 > 10) {
    toastError(scheduleMessages.value.invalidSectionRange)
    return
  }

  const list = scheduleResult.value?.scheduleList
  if (Array.isArray(list)) {
    const newCol = position % 7
    const newRowEnd = row + scheduleLength - 1
    for (const s of list) {
      const exPos = s.position
      if (exPos == null) continue
      const exCol = exPos % 7
      if (newCol !== exCol) continue
      const exRow = s.row != null ? s.row : Math.floor(exPos / 7)
      const exLen = (s.scheduleLength != null ? s.scheduleLength : 1)
      const exRowEnd = exRow + exLen - 1
      if (newRowEnd < exRow || exRowEnd < row) continue
      const exMin = s.minScheduleWeek != null ? s.minScheduleWeek : 1
      const exMax = s.maxScheduleWeek != null ? s.maxScheduleWeek : 20
      if (minWeek <= exMax && maxWeek >= exMin) {
        toastError(scheduleMessages.value.duplicateCourse)
        return
      }
    }
  }

  const payload = {
    scheduleName: name,
    scheduleLocation: location,
    scheduleLength,
    position,
    minScheduleWeek: minWeek,
    maxScheduleWeek: maxWeek
  }

  addCustomSubmitting.value = true
  try {
    await addCustomSchedule(payload)
    toastSuccess(scheduleMessages.value.addSuccess)
    showAddCustomDialog.value = false
    await fetchSchedule()
  } catch (e) {
    // 错误由 request.js 全局拦截器统一提示
  } finally {
    addCustomSubmitting.value = false
  }
}

async function handleDeleteCustomCourse() {
  if (!selectedCourse.value || !isCustomCourse(selectedCourse.value)) return
  const position = selectedCourse.value.position
  const courseId = selectedCourse.value.id
  closeCourseDetail()

  if (window.confirm && window.confirm(scheduleMessages.value.deleteConfirm)) {
    try {
      await deleteCustomSchedule(position, courseId)
      toastSuccess(scheduleMessages.value.deleteSuccess)
      await fetchSchedule()
    } catch (e) {
      // 错误由 request.js 全局拦截器统一提示
    }
  }
}

/** 仅自定义课程可删除：只认后端下发的显式标记 isCustom === true */
function isCustomCourse(course) {
  return course && course.isCustom === true
}

function openCourseDetail(course) {
  selectedCourse.value = course
  showCourseDetail.value = true
}

function getTeacherLabel(teacher) {
  const normalized = String(teacher ?? '').trim()
  return normalized && normalized !== '—' && normalized !== '-' ? normalized : t('schedule.noTeacher')
}

function closeCourseDetail() {
  showCourseDetail.value = false
  selectedCourse.value = null
}

onMounted(() => {
  fetchSchedule()
})
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)] pb-6">
    <!-- Header -->
    <div class="subpage-bar">
      <button type="button" class="subpage-bar__back" @click="$router.back()">
        <ChevronLeft :size="18" aria-hidden="true" />
        <span>{{ t('common.back') }}</span>
      </button>
      <span class="subpage-bar__title">{{ t('schedule.pageTitle') }}</span>
      <button type="button" class="subpage-bar__action" @click="showOptionMenu">{{ t('schedule.more') }}</button>
    </div>

    <!-- Page title / week picker -->
    <header class="schedule-head">
      <h1 class="schedule-title">
        <button type="button" class="schedule-title__button" @click="openWeekPicker">
          <span>{{ scheduleResult ? t('schedule.pageTitleWithWeek', { week: currentWeek }) : t('schedule.pageTitle') }}</span>
          <ChevronDown :size="20" aria-hidden="true" />
        </button>
      </h1>
    </header>

    <!-- Loading: skeleton grid, no invented times or courses -->
    <div v-if="loading" class="schedule-loading" role="status" :aria-label="t('common.loading')">
      <div class="schedule-skeleton" aria-hidden="true">
        <span v-for="cell in 64" :key="'sk-' + cell" class="schedule-skeleton__cell"></span>
      </div>
      <div class="schedule-skeleton-mobile" aria-hidden="true">
        <div class="schedule-skeleton-mobile__strip">
          <span v-for="day in 7" :key="'sk-day-' + day" class="schedule-skeleton-mobile__day"></span>
        </div>
        <span v-for="row in 3" :key="'sk-row-' + row" class="schedule-skeleton-mobile__row"></span>
      </div>
    </div>

    <AppLoadFailed v-else-if="loadFailed" @retry="fetchSchedule" />

    <template v-else>
      <!-- Desktop grid -->
      <div class="schedule-grid-wrap">
        <div class="schedule-grid" :style="{ gridTemplateRows: SCHEDULE_GRID_ROWS }">
          <!-- Corner cell -->
          <div class="schedule-corner" style="grid-column: 1; grid-row: 1;" aria-hidden="true"></div>

          <!-- Day headers -->
          <div
            v-for="(label, idx) in dayLabels"
            :key="'head-' + label"
            class="schedule-dayhead"
            :class="{ 'schedule-dayhead--today': idx === todayIndex && isCurrentWeek }"
            :style="{ gridColumn: idx + 2, gridRow: 1 }"
          >
            <span class="schedule-dayhead__weekday">{{ label }}</span>
            <span class="schedule-dayhead__date tabular-num">{{ dayDateNumbers[idx] }}</span>
          </div>

          <!-- Section pair labels -->
          <div
            v-for="row in sectionRows"
            :key="'index-' + row.start"
            class="schedule-section-label tabular-num"
            :style="{
              gridColumn: 1,
              gridRow: `${periodGridRow(row.start)} / ${periodGridRow(row.start + 1) + 1}`
            }"
          >
            {{ row.label }}
          </div>

          <!-- Empty grid slots -->
          <div
            v-for="(_, index) in 84"
            :key="'slot-' + index"
            class="schedule-slot"
            :class="{ 'schedule-slot--today': (index % 7) === todayIndex && isCurrentWeek }"
            :style="{
              gridColumn: (index % 7) + 2,
              gridRow: periodGridRow(Math.floor(index / 7))
            }"
          ></div>

          <!-- Lunch and dinner bands -->
          <div
            v-for="bandRow in [LUNCH_BAND_ROW, DINNER_BAND_ROW]"
            :key="'band-' + bandRow"
            class="schedule-band"
            :style="{ gridColumn: '1 / -1', gridRow: bandRow }"
            aria-hidden="true"
          ></div>

          <!-- Empty state -->
          <div
            v-if="showEmptyState"
            class="schedule-empty"
            style="grid-column: 2 / -1; grid-row: 2 / -1;"
            aria-live="polite"
          >
            <svg class="shrink-0" width="64" height="64" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1" stroke-linecap="round" stroke-linejoin="round" style="color: var(--c-border)">
              <rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect>
              <line x1="16" y1="2" x2="16" y2="6"></line>
              <line x1="8" y1="2" x2="8" y2="6"></line>
              <line x1="3" y1="10" x2="21" y2="10"></line>
              <path d="M8 14h.01"></path><path d="M12 14h.01"></path><path d="M16 14h.01"></path>
              <path d="M8 18h.01"></path><path d="M12 18h.01"></path><path d="M16 18h.01"></path>
            </svg>
            <p class="schedule-empty__text">{{ t('schedule.empty') }}</p>
          </div>

          <!-- Course blocks -->
          <button
            v-for="(course, index) in filteredList"
            :key="'course-' + index"
            type="button"
            class="schedule-course"
            :class="{ 'schedule-course--selected': selectedCourse === course }"
            :style="getCourseStyle(course)"
            @click="openCourseDetail(course)"
          >
            <span class="schedule-course__name">{{ course.scheduleName }}</span>
            <span v-if="course.scheduleLocation" class="schedule-course__room">{{ course.scheduleLocation }}</span>
          </button>
        </div>
      </div>

      <!-- Mobile day strip and selected-day list -->
      <div class="schedule-mobile">
        <div class="schedule-strip" role="group" :aria-label="t('schedule.dayStripLabel')">
          <button
            v-for="(label, idx) in dayLabels"
            :key="'strip-' + label"
            type="button"
            class="schedule-strip__day"
            :class="{ 'schedule-strip__day--selected': idx === mobileDay }"
            :aria-pressed="idx === mobileDay"
            :aria-label="`${label} ${dayDateNumbers[idx]}`"
            @click="selectMobileDay(idx)"
          >
            <span class="schedule-strip__weekday">{{ label }}</span>
            <span class="schedule-strip__date tabular-num">{{ dayDateNumbers[idx] }}</span>
            <span
              class="schedule-strip__dot"
              :class="{ 'schedule-strip__dot--on': hasClassesOn(idx) }"
              aria-hidden="true"
            ></span>
          </button>
        </div>

        <ol v-if="selectedDayCourses.length" class="schedule-day-list">
          <li v-for="(course, index) in selectedDayCourses" :key="'day-' + index">
            <button type="button" class="schedule-day-row" @click="openCourseDetail(course)">
              <span class="schedule-day-row__section">
                <span class="schedule-day-row__num tabular-num">{{ sectionLabel(course) }}</span>
                <span class="schedule-day-row__unit">{{ t('home.sectionUnit') }}</span>
              </span>
              <span class="schedule-day-row__course">
                <span class="schedule-day-row__name">{{ course.scheduleName }}</span>
                <span v-if="course.scheduleTeacher" class="schedule-day-row__teacher">{{ course.scheduleTeacher }}</span>
              </span>
              <span v-if="roomPlate(course.scheduleLocation)" class="schedule-day-row__plate">
                <span class="schedule-day-row__plate-label">{{ roomPlate(course.scheduleLocation).label || t('home.roomLabel') }}</span>
                <span class="schedule-day-row__plate-code">{{ roomPlate(course.scheduleLocation).code }}</span>
              </span>
            </button>
          </li>
        </ol>
        <p v-else class="schedule-mobile-empty">{{ t('schedule.noClassesDay') }}</p>
      </div>
    </template>

    <!-- Action Sheet -->
    <Teleport to="body">
      <template v-if="showActionSheet">
        <div class="ui-scrim fixed inset-0 bg-black/40 z-[5000]" @click="closeActionSheet"></div>
        <div class="ui-modal fixed inset-x-0 bottom-0 z-[5001] rounded-t-2xl bg-[var(--c-surface)] shadow-2xl animate-slide-up">
          <div class="py-2">
            <button
              @click="onManageCache"
              class="w-full py-3.5 text-center text-body text-[var(--c-text-1)] active:bg-[var(--c-bg)] transition"
            >{{ t('schedule.action.manageCache') }}</button>
            <div class="mx-4 border-t border-[var(--c-divider)]"></div>
            <button
              @click="onRefreshSchedule"
              class="w-full py-3.5 text-center text-body text-[var(--c-text-1)] active:bg-[var(--c-bg)] transition"
            >{{ t('schedule.action.refresh') }}</button>
            <div class="mx-4 border-t border-[var(--c-divider)]"></div>
            <button
              @click="onAddCustomCourse"
              class="w-full py-3.5 text-center text-body text-[var(--c-text-1)] active:bg-[var(--c-bg)] transition"
            >{{ t('schedule.action.addCustomCourse') }}</button>
          </div>
          <div class="border-t-[6px] border-[var(--c-bg)]">
            <button
              @click="closeActionSheet"
              class="w-full py-3.5 text-center text-body font-medium text-[var(--c-text-3)] active:bg-[var(--c-bg)] transition"
            >{{ t('common.cancel') }}</button>
          </div>
          <div class="pb-[env(safe-area-inset-bottom)]"></div>
        </div>
      </template>
    </Teleport>

    <!-- Course detail dialog -->
    <Teleport to="body">
      <template v-if="showCourseDetail && selectedCourse">
        <div class="ui-scrim fixed inset-0 bg-black/40 z-[5000]" @click="closeCourseDetail"></div>
        <div class="ui-modal fixed left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 w-[calc(100%-32px)] max-w-[340px] bg-[var(--c-surface)] rounded-2xl z-[5001] shadow-xl">
          <!-- Header -->
          <div class="flex items-center justify-between px-4 py-3 border-b border-[var(--c-divider)]">
            <h3 class="text-body font-semibold text-[var(--c-text-1)]">{{ t('schedule.detail.title') }}</h3>
            <button @click="closeCourseDetail" class="text-sm text-[var(--c-primary)] font-medium">{{ t('common.close') }}</button>
          </div>
          <!-- Body -->
          <div class="px-4 py-4 space-y-3">
            <div class="flex items-baseline gap-2">
              <span class="text-xs text-[var(--c-text-3)] shrink-0 w-16">{{ t('schedule.detail.name') }}</span>
              <span class="text-sm text-[var(--c-text-1)]">{{ selectedCourse.scheduleName }}</span>
            </div>
            <div class="flex items-baseline gap-2">
              <span class="text-xs text-[var(--c-text-3)] shrink-0 w-16">{{ t('schedule.detail.location') }}</span>
              <span class="text-sm text-[var(--c-text-1)]">{{ selectedCourse.scheduleLocation }}</span>
            </div>
            <div class="flex items-baseline gap-2">
              <span class="text-xs text-[var(--c-text-3)] shrink-0 w-16">{{ t('schedule.detail.teacher') }}</span>
              <span class="text-sm text-[var(--c-text-1)]">{{ getTeacherLabel(selectedCourse.scheduleTeacher) }}</span>
            </div>
            <div class="flex items-baseline gap-2">
              <span class="text-xs text-[var(--c-text-3)] shrink-0 w-16">{{ t('schedule.detail.weekRangeTitle') }}</span>
              <span class="text-sm text-[var(--c-text-1)]">{{ t('schedule.weekRange', { start: selectedCourse.minScheduleWeek, end: selectedCourse.maxScheduleWeek }) }}</span>
            </div>
          </div>
          <!-- Footer -->
          <div v-if="isCustomCourse(selectedCourse)" class="px-4 pb-4 flex justify-center">
            <button
              @click="handleDeleteCustomCourse"
              class="schedule-course-delete w-full max-w-[200px] py-2 rounded-lg text-sm font-medium transition"
            >{{ t('common.delete') }}</button>
          </div>
        </div>
      </template>
    </Teleport>

    <!-- Add custom course dialog -->
    <Teleport to="body">
      <template v-if="showAddCustomDialog">
        <div class="ui-scrim fixed inset-0 bg-black/40 z-[5000]" @click="closeAddCustomDialog"></div>
        <div class="ui-modal fixed left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 w-[calc(100%-32px)] max-w-[380px] max-h-[85vh] overflow-y-auto bg-[var(--c-surface)] rounded-2xl z-[5001] shadow-xl">
          <!-- Header -->
          <div class="flex items-center justify-between px-4 py-3 border-b border-[var(--c-divider)] sticky top-0 bg-[var(--c-surface)] rounded-t-2xl">
            <h3 class="text-body font-semibold text-[var(--c-text-1)]">{{ t('schedule.addDialog.title') }}</h3>
            <button @click="closeAddCustomDialog" class="text-sm text-[var(--c-primary)] font-medium">{{ t('common.close') }}</button>
          </div>
          <!-- Form -->
          <div class="px-4 py-4 space-y-4">
            <!-- 课程名称 -->
            <div>
              <label class="block text-xs text-[var(--c-text-3)] mb-1.5">{{ t('schedule.addDialog.name') }}</label>
              <input
                v-model="addCustomForm.scheduleName"
                type="text"
                maxlength="50"
                :placeholder="t('schedule.addDialog.namePlaceholder')"
                class="ui-control w-full rounded-lg border border-[var(--c-border)] bg-[var(--c-bg)] px-3 py-2 text-sm text-[var(--c-text-1)] placeholder-[var(--c-text-3)] outline-none transition focus:border-[var(--c-primary)] focus:ring-2 focus:ring-[var(--c-primary)]/20"
              />
            </div>
            <!-- 上课地点 -->
            <div>
              <label class="block text-xs text-[var(--c-text-3)] mb-1.5">{{ t('schedule.addDialog.location') }}</label>
              <input
                v-model="addCustomForm.scheduleLocation"
                type="text"
                maxlength="25"
                :placeholder="t('schedule.addDialog.locationPlaceholder')"
                class="ui-control w-full rounded-lg border border-[var(--c-border)] bg-[var(--c-bg)] px-3 py-2 text-sm text-[var(--c-text-1)] placeholder-[var(--c-text-3)] outline-none transition focus:border-[var(--c-primary)] focus:ring-2 focus:ring-[var(--c-primary)]/20"
              />
            </div>
            <!-- 星期几 -->
            <div>
              <label class="block text-xs text-[var(--c-text-3)] mb-1.5">{{ t('schedule.addDialog.dayOfWeek') }}</label>
              <select
                v-model.number="addCustomForm.dayOfWeek"
                class="ui-control w-full rounded-lg border border-[var(--c-border)] bg-[var(--c-bg)] px-3 py-2 text-sm text-[var(--c-text-1)] outline-none transition focus:border-[var(--c-primary)] focus:ring-2 focus:ring-[var(--c-primary)]/20 appearance-none"
              >
                <option v-for="option in dayOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
              </select>
            </div>
            <!-- 开始节数 -->
            <div>
              <label class="block text-xs text-[var(--c-text-3)] mb-1.5">{{ t('schedule.addDialog.startSection') }}</label>
              <select
                v-model.number="addCustomForm.startSection"
                class="ui-control w-full rounded-lg border border-[var(--c-border)] bg-[var(--c-bg)] px-3 py-2 text-sm text-[var(--c-text-1)] outline-none transition focus:border-[var(--c-primary)] focus:ring-2 focus:ring-[var(--c-primary)]/20 appearance-none"
              >
                <option v-for="option in sectionOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
              </select>
            </div>
            <!-- 占用节数 -->
            <div>
              <label class="block text-xs text-[var(--c-text-3)] mb-1.5">{{ t('schedule.addDialog.scheduleLength') }}</label>
              <select
                v-model.number="addCustomForm.scheduleLength"
                class="ui-control w-full rounded-lg border border-[var(--c-border)] bg-[var(--c-bg)] px-3 py-2 text-sm text-[var(--c-text-1)] outline-none transition focus:border-[var(--c-primary)] focus:ring-2 focus:ring-[var(--c-primary)]/20 appearance-none"
              >
                <option v-for="option in lengthOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
              </select>
            </div>
            <!-- 周次范围 -->
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="block text-xs text-[var(--c-text-3)] mb-1.5">{{ t('schedule.addDialog.minWeek') }}</label>
                <select
                  v-model.number="addCustomForm.minScheduleWeek"
                  class="ui-control w-full rounded-lg border border-[var(--c-border)] bg-[var(--c-bg)] px-3 py-2 text-sm text-[var(--c-text-1)] outline-none transition focus:border-[var(--c-primary)] focus:ring-2 focus:ring-[var(--c-primary)]/20 appearance-none"
                >
                  <option v-for="option in weekOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
                </select>
              </div>
              <div>
                <label class="block text-xs text-[var(--c-text-3)] mb-1.5">{{ t('schedule.addDialog.maxWeek') }}</label>
                <select
                  v-model.number="addCustomForm.maxScheduleWeek"
                  class="ui-control w-full rounded-lg border border-[var(--c-border)] bg-[var(--c-bg)] px-3 py-2 text-sm text-[var(--c-text-1)] outline-none transition focus:border-[var(--c-primary)] focus:ring-2 focus:ring-[var(--c-primary)]/20 appearance-none"
                >
                  <option v-for="option in weekOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
                </select>
              </div>
            </div>
          </div>
          <!-- Submit -->
          <div class="px-4 pb-4 flex justify-center">
            <button
              type="button"
              :disabled="addCustomSubmitting"
              @click="submitAddCustom"
              class="w-full max-w-[200px] py-2.5 rounded-full bg-[var(--c-primary)] text-[var(--c-on-primary)] text-sm font-semibold transition duration-[0.12s] active:scale-[0.98] disabled:opacity-50"
            >
              {{ addCustomSubmitting ? t('schedule.addDialog.submitting') : t('schedule.addDialog.submit') }}
            </button>
          </div>
        </div>
      </template>
    </Teleport>

    <!-- Week picker bottom sheet -->
    <Teleport to="body">
      <template v-if="showWeekPicker">
        <div class="ui-scrim fixed inset-0 bg-black/40 z-[5000]" @click="closeWeekPicker"></div>
        <div class="ui-modal fixed inset-x-0 bottom-0 z-[5001] rounded-t-2xl bg-[var(--c-surface)] shadow-2xl max-h-[70vh] flex flex-col animate-slide-up">
          <!-- Header -->
          <div class="flex items-center justify-between px-4 py-3 border-b border-[var(--c-divider)] shrink-0">
            <button @click="closeWeekPicker" class="text-sm text-[var(--c-text-3)]">{{ t('common.cancel') }}</button>
            <span class="text-body font-semibold text-[var(--c-text-1)]">{{ t('schedule.selectWeek') }}</span>
            <div class="w-10"></div>
          </div>
          <!-- Options -->
          <div class="overflow-y-auto py-2" style="-webkit-overflow-scrolling: touch;">
            <button
              v-for="opt in weekPickerOptions"
              :key="opt.value"
              type="button"
              class="w-full py-3 text-center text-body transition active:bg-[var(--c-bg)]"
              :class="opt.value === currentWeek ? 'text-[var(--c-primary)] font-semibold' : 'text-[var(--c-text-1)]'"
              @click="selectWeek(opt.value)"
            >
              {{ opt.label }}
            </button>
          </div>
          <div class="pb-[env(safe-area-inset-bottom)]"></div>
        </div>
      </template>
    </Teleport>
  </div>
</template>

<style scoped>
.schedule-head {
  padding: 20px 20px 10px;
}

.schedule-title {
  margin: 0;
}

.schedule-title__button {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--c-text-1);
  font: inherit;
  font-size: 22px;
  font-weight: 600;
  line-height: 1.4;
  cursor: pointer;
}

.schedule-title__button:hover {
  color: var(--c-primary);
}

.schedule-loading {
  padding: 0 0 24px;
}

.schedule-skeleton {
  display: grid;
  grid-template-columns: 64px repeat(7, minmax(0, 1fr));
  grid-auto-rows: 64px;
  overflow: hidden;
  border: 1px solid var(--c-border);
  border-radius: 10px;
}

.schedule-skeleton__cell {
  border-right: 1px solid var(--c-divider);
  border-bottom: 1px solid var(--c-divider);
  background: var(--c-surface-sunken);
  opacity: 0.55;
}

.schedule-skeleton-mobile {
  display: none;
}

.schedule-skeleton-mobile__strip {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 4px;
}

.schedule-skeleton-mobile__day {
  height: 58px;
  border-radius: 10px;
  background: var(--c-surface-sunken);
}

.schedule-skeleton-mobile__row {
  display: block;
  height: 58px;
  margin-top: 12px;
  border-radius: 8px;
  background: var(--c-surface-sunken);
}

.schedule-grid-wrap {
  width: 100%;
  overflow-x: auto;
  background: var(--c-surface);
}

.schedule-grid {
  display: grid;
  min-width: 640px;
  grid-template-columns: 64px repeat(7, minmax(0, 1fr));
}

.schedule-corner {
  border-right: 1px solid var(--c-border);
  border-bottom: 1px solid var(--c-divider);
  background: var(--c-surface);
}

.schedule-dayhead {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  border-right: 1px solid var(--c-divider);
  border-bottom: 1px solid var(--c-divider);
  background: var(--c-surface);
  color: var(--c-text-1);
  font-size: 13px;
  line-height: 1.2;
}

.schedule-dayhead__date {
  font-weight: 600;
}

.schedule-dayhead--today {
  color: var(--c-primary);
  box-shadow: inset 0 -3px 0 var(--c-primary);
}

.schedule-section-label {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  overflow: hidden;
  padding-right: 10px;
  border-right: 1px solid var(--c-border);
  border-bottom: 1px solid var(--c-divider);
  background: var(--c-surface);
  color: var(--c-text-3);
  font-size: 13px;
  line-height: 1.2;
  white-space: nowrap;
}

.schedule-slot {
  border-right: 1px solid var(--c-divider);
  border-bottom: 1px solid var(--c-divider);
  background: var(--c-bg);
}

.schedule-slot--today {
  background: color-mix(in srgb, var(--c-primary) 6%, var(--c-bg));
}

.schedule-band {
  background: var(--c-surface-sunken);
}

.schedule-empty {
  z-index: 10;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.schedule-empty__text {
  margin: 12px 0 0;
  color: var(--c-text-3);
  font-size: 15px;
}

.schedule-course {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
  margin: 2px;
  padding: 8px;
  overflow: hidden;
  border: 0;
  border-left: 3px solid var(--c-primary);
  border-radius: 6px;
  background: var(--c-surface-sunken);
  color: var(--c-text-1);
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: background-color 0.12s ease;
}

.schedule-course:hover {
  background: color-mix(in srgb, var(--c-primary) 10%, var(--c-surface-sunken));
}

.schedule-course__name {
  color: var(--c-text-1);
  font-size: 15px;
  font-weight: 600;
  line-height: 1.4;
  overflow-wrap: break-word;
  hyphens: auto;
}

/* Latin course names are long words; keep them whole in a narrow day column. */
.schedule-course__name:lang(en) {
  font-size: 14px;
}

.schedule-course__room {
  color: var(--c-text-2);
  font-size: 13px;
  line-height: 1.4;
}

/* Selection is a 2px primary-ink ring, never a fill. */
.schedule-course--selected {
  box-shadow: inset 0 0 0 2px var(--c-primary-ink);
}

.schedule-course-delete {
  border: 1px solid color-mix(in srgb, var(--c-danger) 42%, transparent);
  background: color-mix(in srgb, var(--c-danger) 8%, var(--c-surface));
  color: var(--c-danger);
}

.schedule-course-delete:active {
  background: color-mix(in srgb, var(--c-danger) 14%, var(--c-surface));
}

/* Mobile: seven-day strip + selected day list */
.schedule-mobile {
  display: none;
  padding: 4px 20px 24px;
}

.schedule-strip {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 4px;
  padding: 6px 0 16px;
}

.schedule-strip__day {
  display: flex;
  min-height: 58px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 1px;
  padding: 6px 2px 4px;
  border: 1px solid var(--c-border);
  border-radius: 10px;
  background: var(--c-surface);
  color: var(--c-text-2);
  font: inherit;
  cursor: pointer;
}

.schedule-strip__weekday {
  font-size: 13px;
  line-height: 1.2;
}

.schedule-strip__date {
  color: var(--c-text-1);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.2;
}

.schedule-strip__dot {
  width: 5px;
  height: 5px;
  margin-top: 3px;
  border-radius: 50%;
  background: var(--c-primary);
  visibility: hidden;
}

.schedule-strip__dot--on {
  visibility: visible;
}

.schedule-strip__day--selected {
  border-color: var(--c-primary);
  background: var(--c-primary);
  color: var(--c-on-primary);
}

.schedule-strip__day--selected .schedule-strip__date {
  color: var(--c-on-primary);
}

.schedule-strip__day--selected .schedule-strip__dot {
  background: var(--c-on-primary);
}

.schedule-day-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.schedule-day-list li:first-child .schedule-day-row {
  border-top: 0;
}

.schedule-day-row {
  display: grid;
  width: 100%;
  grid-template-columns: 72px minmax(0, 1fr);
  align-items: center;
  gap: 12px;
  padding: 18px 0;
  border: 0;
  border-top: 1px solid var(--c-divider);
  background: transparent;
  color: var(--c-text-1);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.schedule-day-row__section {
  display: flex;
  align-items: baseline;
  gap: 4px;
}

.schedule-day-row__num {
  color: var(--c-text-1);
  font-size: 20px;
  font-weight: 600;
  line-height: 1.2;
}

.schedule-day-row__unit {
  color: var(--c-text-2);
  font-size: 15px;
}

.schedule-day-row__course {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.schedule-day-row__name {
  color: var(--c-text-1);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.schedule-day-row__teacher {
  color: var(--c-text-2);
  font-size: 15px;
  line-height: 1.6;
}

.schedule-day-row__plate {
  grid-column: 2;
  justify-self: start;
  display: inline-flex;
  align-items: baseline;
  gap: 8px;
  padding: 3px 10px;
  border: 1px solid var(--c-text-2);
  border-radius: 6px;
  white-space: nowrap;
}

.schedule-day-row__plate-label {
  color: var(--c-text-2);
  font-size: 13px;
}

.schedule-day-row__plate-code {
  color: var(--c-text-1);
  font-size: 18px;
  font-weight: 600;
}

.schedule-mobile-empty {
  margin: 18px 0;
  color: var(--c-text-2);
  font-size: 16px;
}

.schedule-title__button:focus-visible,
.schedule-course:focus-visible,
.schedule-strip__day:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}

@media (max-width: 759px) {
  .schedule-grid-wrap {
    display: none;
  }

  .schedule-mobile {
    display: block;
  }

  .schedule-skeleton {
    display: none;
  }

  .schedule-skeleton-mobile {
    display: block;
    padding: 4px 20px 24px;
  }

  .schedule-head {
    padding: 18px 20px 6px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .schedule-course {
    transition: none;
  }
}
</style>

<style>
@keyframes slide-up {
  from { transform: translateY(100%); }
  to { transform: translateY(0); }
}
.animate-slide-up {
  animation: slide-up 0.25s ease-out;
}
</style>
