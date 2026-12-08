<script setup>
import { RouterLink } from 'vue-router'
import { onMounted, onActivated, onDeactivated, onUnmounted, ref, computed } from 'vue'
import { useI18n } from 'vue-i18n'
import {
  ArrowUpRight, BarChart3, CalendarDays, Camera, ClipboardCheck, CreditCard, Database,
  Dumbbell, GraduationCap, Heart, HeartHandshake, Languages, Library, MapPin, MessagesSquare,
  Package, Search, ShoppingBag, Truck, X
} from 'lucide-vue-next'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import SeasonalAccent from '@/components/ui/SeasonalAccent.vue'
import { ALL_FEATURES, getLocalizedFeatures } from '@/constants/features'
import { featureGroupOf } from '@/constants/featureGroups'
import { migrateLegacyFeatureConfig, USER_FEATURES_MIGRATION_KEY, USER_FEATURES_STORAGE_KEY } from '@/constants/featureVisibility'
import { getSchedule, getSectionTimes } from '@/api/schedule'
import request from '@/utils/request'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { messageUnread, refreshMessageUnread } from '@/composables/useMessageUnread'
import {
  campusDateLabel, campusDayKey, delayUntilCampusTimeMs, getCachedSectionTimes,
  headlineForNextClass, loadSectionTimes, roomPlate, sectionLabel, selectNextTodayClass,
  selectTodayCourses, todayColumn
} from './homeToday'
import { countPendingDelivery, filterEntries, selectChecklistItems } from './homeChecklist'

const STORAGE_KEY = USER_FEATURES_STORAGE_KEY
const MIGRATION_KEY = USER_FEATURES_MIGRATION_KEY
const WEEK_TOTAL = 20


const FEATURE_ICONS = {
  grade: BarChart3,
  schedule: CalendarDays,
  cet: Languages,
  kaoyan: GraduationCap,
  spare: Search,
  collection: Library,
  card: CreditCard,
  pe: Dumbbell,
  data: Database,
  evaluate: ClipboardCheck,
  ershou: ShoppingBag,
  delivery: Package,
  lostandfound: MapPin,
  secret: Heart,
  dating: HeartHandshake,
  express: Truck,
  topic: MessagesSquare,
  photograph: Camera
}

const { t, locale } = useI18n()

const localizedFeatures = computed(() => getLocalizedFeatures(ALL_FEATURES, t))

function migrateFeatureConfig(config) {
  if (!config || typeof config !== 'object') return config
  if (localStorage.getItem(MIGRATION_KEY)) return config
  const migrated = migrateLegacyFeatureConfig(config)
  localStorage.setItem(STORAGE_KEY, JSON.stringify(migrated))
  localStorage.setItem(MIGRATION_KEY, '1')
  return migrated
}

const featuresConfig = ref(null)
function loadFeaturesConfig() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    let config = raw ? JSON.parse(raw) : {}
    config = migrateFeatureConfig(config)
    featuresConfig.value = config
  } catch (_) {
    featuresConfig.value = {}
  }
}
onMounted(loadFeaturesConfig)
onActivated(loadFeaturesConfig)

// Load today's schedule; a failure shows AppLoadFailed with a retry.
const todayState = ref('loading') // loading | ready | unavailable | failed
const todayCourses = ref([])
const scheduleWeek = ref(null)
const todayDate = ref(new Date())
const sectionTimes = ref(getCachedSectionTimes())
const todayRequest = useLatestRequest()

let courseEndTimer = null
let isComponentActive = false

function isPageVisible() {
  if (typeof document === 'undefined') return true
  return document.visibilityState !== 'hidden' && !document.hidden
}

function clearCourseEndTimer() {
  if (courseEndTimer !== null) {
    clearTimeout(courseEndTimer)
    courseEndTimer = null
  }
}

const nextClassSelection = computed(() =>
  selectNextTodayClass(todayCourses.value, sectionTimes.value, todayDate.value)
)

const displayedCourses = computed(() => {
  const selection = nextClassSelection.value
  if (selection.status === 'next-class' || selection.status === 'fallback') {
    return [selection.course, ...selection.remainingCourses]
  }
  return []
})

const NEXT_CAMPUS_MIDNIGHT_MS = 24 * 60 * 60 * 1000

// One timer: the earlier of the next course end and the next Beijing midnight.
function scheduleCourseEndTimer(referenceDate = todayDate.value) {
  clearCourseEndTimer()
  if (!isComponentActive || !isPageVisible() || todayState.value !== 'ready') return
  const selection = nextClassSelection.value
  const targets = [NEXT_CAMPUS_MIDNIGHT_MS]
  if (selection.status === 'next-class' && selection.nextReevaluationMs != null) {
    targets.push(selection.nextReevaluationMs)
  }
  const delays = targets
    .map((target) => delayUntilCampusTimeMs(target, referenceDate))
    .filter((delay) => delay != null)
  if (delays.length === 0) return
  courseEndTimer = setTimeout(() => {
    courseEndTimer = null
    reevaluateTodaySchedule()
  }, Math.min(...delays))
}

async function reevaluateTodaySchedule() {
  if (!isComponentActive || !isPageVisible()) return
  const now = new Date()
  if (campusDayKey(now) !== campusDayKey(todayDate.value)) {
    await loadTodayCourses()
    return
  }
  todayDate.value = now
  if (!getCachedSectionTimes()) {
    // Retry even while the schedule is still loading; loadTodayCourses keeps a newer value.
    const times = await loadSectionTimes(getSectionTimes)
    if (!isComponentActive) return
    if (times) {
      sectionTimes.value = times
      const after = new Date()
      if (campusDayKey(after) !== campusDayKey(todayDate.value)) {
        // The campus day changed meanwhile: today's courses are stale.
        await loadTodayCourses()
        return
      }
      todayDate.value = after
    }
  }
  scheduleCourseEndTimer(todayDate.value)
}

function handleVisibilityChange() {
  if (!isPageVisible()) {
    clearCourseEndTimer()
    return
  }
  reevaluateTodaySchedule()
}

const cardSummary = ref(null)
const recentNotices = ref([])

async function loadTodayCourses() {
  const task = todayRequest.begin()
  if (todayCourses.value.length === 0) todayState.value = 'loading'
  try {
    const [res, timesData] = await Promise.all([
      getSchedule(undefined, { signal: task.signal, skipErrorTip: true }),
      loadSectionTimes(getSectionTimes)
    ])
    if (!task.isCurrent()) return
    const date = new Date()
    todayDate.value = date
    sectionTimes.value = timesData ?? sectionTimes.value
    const week = res?.data?.week
    scheduleWeek.value = Number.isInteger(week) ? week : null
    const courses = res?.success && res.data
      ? selectTodayCourses(res.data.scheduleList, week, todayColumn(date))
      : null
    if (courses !== null) {
      todayCourses.value = courses
      todayState.value = 'ready'
      scheduleCourseEndTimer(date)
    } else {
      todayState.value = 'unavailable'
      clearCourseEndTimer()
    }
  } catch (error) {
    if (task.isCurrent() && !error?.cancelled) {
      todayState.value = 'failed'
      clearCourseEndTimer()
    }
  }
}

async function loadEditorialRailData() {
  try {
    const [cardRes, noticeRes] = await Promise.allSettled([
      request.get('/card/info', { skipErrorTip: true }),
      request.get('/information/announcement/start/0/size/3', { skipErrorTip: true })
    ])
    if (cardRes.status === 'fulfilled' && cardRes.value?.data) {
      const payload = cardRes.value.data?.data ?? cardRes.value.data
      if (payload && typeof payload === 'object') {
        cardSummary.value = payload
      }
    }
    if (noticeRes.status === 'fulfilled' && Array.isArray(noticeRes.value?.data)) {
      recentNotices.value = noticeRes.value.data.slice(0, 3)
    }
  } catch (_) {}
}

// "Still to do" only lists real pending work: unread messages, unread notices
// and parcel errands that are still open. No data means no section.
const deliveryPending = ref(0)
const todoState = ref('loading') // loading | ready

async function loadChecklist() {
  todoState.value = 'loading'
  deliveryPending.value = 0
  try {
    const results = await Promise.allSettled([
      refreshMessageUnread(),
      request.get('/delivery/mine', { skipErrorTip: true })
    ])
    const delivery = results[1]
    if (delivery.status === 'fulfilled' && delivery.value?.success) {
      deliveryPending.value = countPendingDelivery(delivery.value.data)
    }
  } finally {
    todoState.value = 'ready'
  }
}

onMounted(() => {
  isComponentActive = true
  if (typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', handleVisibilityChange)
  }
  loadTodayCourses()
  loadEditorialRailData()
  loadChecklist()
})
onActivated(() => {
  isComponentActive = true
  loadTodayCourses()
  loadChecklist()
})
onDeactivated(() => {
  isComponentActive = false
  clearCourseEndTimer()
})
onUnmounted(() => {
  isComponentActive = false
  clearCourseEndTimer()
  if (typeof document !== 'undefined') {
    document.removeEventListener('visibilitychange', handleVisibilityChange)
  }
})

const visibleFeatures = computed(() => {
  const config = featuresConfig.value
  return localizedFeatures.value.filter((feature) => {
    if (!config || Object.keys(config).length === 0) return feature.defaultVisible !== false
    return config[feature.id] !== false
  }).map((feature) => ({
    id: feature.id,
    title: feature.name,
    description: feature.description,
    path: feature.path,
    category: featureGroupOf(feature.id),
    icon: FEATURE_ICONS[feature.id] || GraduationCap
  }))
})

const categories = computed(() => [
  { id: 'all', label: t('home.categoryAll') },
  { id: 'study', label: t('home.categoryStudy') },
  { id: 'life', label: t('home.categoryLife') },
  { id: 'social', label: t('home.categorySocial') }
])

const activeCategory = ref('all')
const query = ref('')
const entries = computed(() => filterEntries(visibleFeatures.value, activeCategory.value, query.value))

const entrySections = computed(() => [
  { id: 'study', title: t('home.sectionStudy'), items: entries.value.filter((entry) => entry.category === 'study') },
  { id: 'life', title: t('home.sectionLife'), items: entries.value.filter((entry) => entry.category === 'life') },
  { id: 'social', title: t('home.sectionSocial'), items: entries.value.filter((entry) => entry.category === 'social') }
].filter((section) => section.items.length > 0))

const checklist = computed(() => selectChecklistItems({
  interaction: messageUnread.interaction,
  service: messageUnread.service,
  announcement: messageUnread.announcement,
  deliveryPending: deliveryPending.value,
  errors: messageUnread.errors
}, t))

const showChecklist = computed(() => todoState.value === 'loading' || checklist.value.length > 0)

const todayLabel = computed(() => {
  try {
    return campusDateLabel(todayDate.value, locale.value)
  } catch (_) {
    return ''
  }
})

const todayEyebrow = computed(() => {
  if (
    todayState.value === 'ready'
    && nextClassSelection.value.status === 'next-class'
    && nextClassSelection.value.startTime
  ) {
    return t('home.nextClassWithTime', { time: nextClassSelection.value.startTime })
  }
  return t('home.nextClassTitle')
})

const firstCourseBadge = computed(() => {
  if (nextClassSelection.value.status === 'next-class') return t('home.nextClassBadge')
  // Fallback still knows the first course's start time when that period has one.
  if (nextClassSelection.value.status === 'fallback' && nextClassSelection.value.startTime) {
    return t('home.firstTodayWithTime', { time: nextClassSelection.value.startTime })
  }
  return t('home.firstToday')
})

const headline = computed(() => (
  todayState.value === 'ready'
    ? headlineForNextClass(todayCourses.value, nextClassSelection.value, t)
    : ''
))

const rulerTicks = computed(() => {
  const week = scheduleWeek.value
  if (!week) return []
  return Array.from({ length: WEEK_TOTAL }, (_, index) => {
    const tickWeek = index + 1
    return {
      week: tickWeek,
      state: tickWeek < week ? 'past' : tickWeek === week ? 'current' : 'future',
      label: [1, 5, 10, 15, 20].includes(tickWeek)
    }
  })
})

const cardBalance = computed(() => {
  const value = cardSummary.value?.cardBalance
  if (value === undefined || value === null || value === '') return null
  return value
})

const showAside = computed(() => cardBalance.value !== null || recentNotices.value.length > 0)
</script>

<template>
  <div class="home-page">
    <header class="home-hero">
      <div class="home-brand">
        <img class="home-brand__mark" src="/favicon.svg" alt="" aria-hidden="true" width="44" height="44" />
        <span class="home-brand__text">
          <span class="home-brand__name">{{ $t('about.appName') }}</span>
          <span class="home-brand__line">{{ $t('home.subtitle') }}</span>
        </span>
      </div>

      <form class="home-search" role="search" @submit.prevent>
        <Search class="home-search__icon" aria-hidden="true" />
        <input
          v-model="query"
          class="home-search__input"
          type="search"
          :aria-label="$t('home.searchLabel')"
          :placeholder="$t('home.searchPlaceholder')"
        />
        <button
          v-if="query"
          type="button"
          class="home-search__clear"
          :aria-label="$t('home.searchClear')"
          @click="query = ''"
        >
          <X aria-hidden="true" />
        </button>
      </form>

      <nav class="home-cats" :aria-label="$t('home.categoryLabel')">
        <button
          v-for="category in categories"
          :key="category.id"
          type="button"
          class="home-cat"
          :class="{ 'home-cat--active': activeCategory === category.id }"
          :aria-pressed="activeCategory === category.id"
          @click="activeCategory = category.id"
        >
          {{ category.label }}
        </button>
      </nav>
    </header>

    <section class="home-today" :aria-busy="todayState === 'loading'">
      <SeasonalAccent />
      <div class="home-today__head">
        <div class="home-today__heading">
          <p class="home-today__eyebrow">{{ todayEyebrow }}</p>
          <h1 v-if="todayState === 'ready'" id="home-today-title" class="home-headline">{{ headline }}</h1>
          <span v-else class="home-headline-skeleton" aria-hidden="true"></span>
        </div>
        <RouterLink to="/schedule" class="home-week-link">{{ $t('home.openWeek') }}</RouterLink>
      </div>

      <p v-if="todayLabel || scheduleWeek" class="home-date">
        <span v-if="todayLabel">{{ todayLabel }}</span>
        <span v-if="todayLabel && scheduleWeek" class="home-date__dot" aria-hidden="true">·</span>
        <span v-if="scheduleWeek" class="home-date__week">
          {{ $t('home.weekPrefix') }}<strong class="tabular-num">{{ scheduleWeek }}</strong>{{ $t('home.weekSuffix', { total: WEEK_TOTAL }) }}
        </span>
      </p>

      <div
        v-if="scheduleWeek"
        class="home-ruler"
        role="img"
        :aria-label="$t('home.weekOfTotal', { week: scheduleWeek, total: WEEK_TOTAL })"
      >
        <div class="home-ruler__grid">
          <span
            v-for="tick in rulerTicks"
            :key="tick.week"
            class="home-ruler__col"
            :class="`home-ruler__col--${tick.state}`"
          >
            <span class="home-ruler__tick"></span>
            <span v-if="tick.label" class="home-ruler__label tabular-num">{{ tick.week }}</span>
          </span>
        </div>
      </div>

      <AppLoadFailed v-if="todayState === 'failed'" @retry="loadTodayCourses" />

      <template v-else-if="todayState === 'loading' && todayCourses.length === 0">
        <ul class="home-today__list home-today__list--skeleton" aria-hidden="true">
          <li v-for="n in 2" :key="n" class="home-today__item home-today__item--skeleton">
            <span class="home-skeleton home-skeleton--short"></span>
            <span class="home-skeleton"></span>
            <span class="home-skeleton home-skeleton--plate"></span>
          </li>
        </ul>
      </template>

      <p v-else-if="todayState === 'unavailable'" class="home-today__unavailable">
        {{ $t('home.todayUnavailable') }}
      </p>

      <template v-else>
        <p v-if="nextClassSelection.status === 'all-ended'" class="home-today__ended">
          {{ $t('home.todayAllEndedDesc') }}
        </p>
        <ol v-else-if="displayedCourses.length" class="home-today__list">
          <li
            v-for="(course, idx) in displayedCourses"
            :key="course.key"
            class="home-today__item"
            :class="{ 'home-today__item--first': idx === 0 }"
          >
            <span class="home-today__section">
              <span class="home-today__section-line">
                <span class="home-today__section-num tabular-num">{{ sectionLabel(course) }}</span>
                <span class="home-today__section-unit">{{ $t('home.sectionUnit') }}</span>
              </span>
              <span v-if="idx === 0" class="home-today__first">{{ firstCourseBadge }}</span>
            </span>
            <span class="home-today__course">
              <span class="home-today__name">{{ course.name }}</span>
              <span v-if="course.teacher" class="home-today__teacher">{{ course.teacher }}</span>
            </span>
            <span v-if="roomPlate(course.location)" class="home-today__plate">
              <span class="home-today__plate-label">{{ roomPlate(course.location).label || $t('home.roomLabel') }}</span>
              <span class="home-today__plate-code">{{ roomPlate(course.location).code }}</span>
            </span>
          </li>
        </ol>
      </template>
    </section>

    <div class="home-layout" :class="{ 'home-layout--single': !showAside }">
      <div class="home-main">
        <section v-if="showChecklist" class="home-todo" :aria-busy="todoState === 'loading'">
          <h2 class="home-todo__title">
            <span>{{ $t('home.todoTitle') }}</span>
            <span v-if="todoState === 'ready' && checklist.length" class="home-todo__count">
              {{ $t('home.todoCount', { count: checklist.length }) }}
            </span>
          </h2>
          <div v-if="todoState === 'loading'" class="home-todo__skeletons" aria-hidden="true">
            <div v-for="n in 2" :key="n" class="home-todo__row home-todo__row--skeleton">
              <span class="home-skeleton home-skeleton--dot"></span>
              <span class="home-skeleton"></span>
            </div>
          </div>
          <ul v-else class="home-todo__list">
            <li v-for="item in checklist" :key="item.key" class="home-todo__row">
              <span class="home-todo__ring" aria-hidden="true"></span>
              <span class="home-todo__body">
                <RouterLink :to="item.to" class="home-todo__item-title">{{ item.title }}</RouterLink>
                <span class="home-todo__meta">
                  <span class="home-todo__tag">{{ item.tag }}</span>
                  <span>{{ item.meta }}</span>
                </span>
              </span>
              <RouterLink :to="item.to" class="home-todo__action">{{ $t('home.todoOpen') }}</RouterLink>
            </li>
          </ul>
        </section>

      </div>

      <aside v-if="showAside" class="home-aside">
        <section v-if="cardBalance !== null" class="home-aside__block">
          <h2 class="home-aside__label">{{ $t('home.todayCardTitle') }}</h2>
          <RouterLink to="/card" class="home-row home-row--balance">
            <span class="home-row__label">{{ $t('home.balanceLabel') }}</span>
            <span class="home-row__balance tabular-num">
              {{ cardBalance }}<span class="home-row__unit">{{ $t('card.amountUnit') }}</span>
            </span>
          </RouterLink>
        </section>

        <section v-if="recentNotices.length" class="home-aside__block">
          <div class="home-aside__head">
            <h2 class="home-aside__label">{{ $t('home.railNoticeTitle') }}</h2>
            <RouterLink to="/info" class="home-aside__more">{{ $t('home.todayMore') }}</RouterLink>
          </div>
          <div class="home-links">
            <RouterLink
              v-for="notice in recentNotices"
              :key="notice.id"
              :to="notice.id ? `/info/announcements/${notice.id}` : '/info'"
              class="home-row home-notice"
            >
              <span class="home-notice__body">
                <span class="home-link__title">{{ notice.title }}</span>
                <span v-if="notice.publishTime" class="home-notice__time">{{ notice.publishTime }}</span>
              </span>
              <span class="home-link__chevron" aria-hidden="true">›</span>
            </RouterLink>
          </div>
        </section>
      </aside>
    </div>

    <section class="home-entries" :aria-labelledby="'home-entries-title'">
      <div class="home-entries__head">
        <h2 id="home-entries-title" class="home-entries__title">{{ $t('home.entriesTitle') }}</h2>
        <span class="home-entries__count">{{ $t('home.entriesCount', { count: entries.length }) }}</span>
      </div>
      <p v-if="entries.length === 0" class="home-entries__empty">{{ $t('home.entriesEmpty') }}</p>
      <div v-else class="home-entries__groups">
        <section v-for="section in entrySections" :key="section.id" class="home-entries__group">
          <h3 class="home-entries__group-title">{{ section.title }}</h3>
          <div class="home-entries__grid">
            <RouterLink
              v-for="entry in section.items"
              :key="entry.id"
              :to="entry.path"
              class="home-entry home-link"
            >
              <span class="home-entry__plate" aria-hidden="true">
                <component :is="entry.icon" class="home-entry__icon" />
              </span>
              <span class="home-entry__body">
                <span class="home-entry__name">
                  {{ entry.title }}
                  <ArrowUpRight class="home-entry__arrow" aria-hidden="true" />
                </span>
                <span class="home-entry__desc">{{ entry.description }}</span>
              </span>
            </RouterLink>
          </div>
        </section>
      </div>
    </section>
  </div>
</template>

<style scoped>
.home-page {
  width: 100%;
  max-width: 1120px;
  margin: 0 auto;
  padding: 8px 0 48px;
}

/* Hero: brand, search and categories */
.home-hero {
  margin-bottom: 28px;
}

.home-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 22px;
}

.home-brand__mark {
  width: 44px;
  height: 44px;
  flex: none;
  border-radius: 12px;
}

.home-brand__text {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.home-brand__name {
  color: var(--c-text-1);
  font-size: 22px;
  font-weight: 600;
  line-height: 1.3;
  letter-spacing: -0.01em;
}

.home-brand__line {
  color: var(--c-text-2);
  font-size: 15px;
  line-height: 1.5;
}

.home-search {
  display: flex;
  max-width: 760px;
  align-items: center;
  gap: 10px;
  margin: 0 auto 18px;
  padding: 0 18px;
  border: 1px solid var(--c-border);
  border-radius: 40px;
  background: var(--c-surface);
  box-shadow: var(--shadow-sm);
}

.home-search__icon {
  width: 18px;
  height: 18px;
  flex: none;
  color: var(--c-text-3);
}

.home-search__input {
  width: 100%;
  min-height: 56px;
  border: 0;
  outline: none;
  background: transparent;
  color: var(--c-text-1);
  font: inherit;
  font-size: 16px;
}

.home-search__input::placeholder {
  color: var(--c-text-3);
}

.home-search__input::-webkit-search-cancel-button {
  display: none;
}

.home-search__clear {
  display: inline-flex;
  width: 30px;
  height: 30px;
  flex: none;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 50%;
  background: var(--c-surface-sunken);
  color: var(--c-text-2);
  cursor: pointer;
}

.home-search__clear svg {
  width: 15px;
  height: 15px;
}

.home-cats {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding: 2px 0;
  scrollbar-width: none;
}

.home-cats::-webkit-scrollbar {
  display: none;
}

.home-cat {
  flex: none;
  min-height: 38px;
  padding: 0 16px;
  border: 1px solid var(--c-border);
  border-radius: 20px;
  background: var(--c-surface);
  color: var(--c-text-2);
  font: inherit;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: border-color 0.15s ease, color 0.15s ease, background-color 0.15s ease;
}

.home-cat:hover {
  border-color: color-mix(in srgb, var(--c-primary) 40%, var(--c-border));
  color: var(--c-primary);
}

.home-cat--active {
  border-color: var(--c-text-1);
  background: var(--c-text-1);
  color: var(--c-surface);
}

/* Next-class card */
.home-today {
  position: relative;
  overflow: hidden;
  padding: 26px 28px;
  border: 1px solid var(--c-border);
  border-radius: 20px;
  background: var(--c-surface);
  box-shadow: var(--shadow-md);
}

.home-today > :not(.seasonal-accent) {
  position: relative;
  z-index: 1;
}

.home-today :deep(.seasonal-accent) {
  z-index: 0;
}

.home-today :deep(.seasonal-accent__motif) {
  top: -40px;
  right: -46px;
  width: 190px;
  height: 192px;
}

.home-today__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
}

.home-today__heading {
  min-width: 0;
}

.home-today__eyebrow {
  margin: 0 0 4px;
  color: var(--c-text-3);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.06em;
}

.home-headline {
  margin: 0;
  color: var(--c-text-1);
  font-size: 28px;
  font-weight: 600;
  line-height: 1.35;
  letter-spacing: -0.01em;
}

.home-headline-skeleton {
  display: block;
  width: min(70%, 420px);
  height: 32px;
  margin-top: 4px;
  border-radius: 6px;
  background: var(--c-surface-sunken);
}

.home-week-link {
  display: inline-flex;
  min-height: 40px;
  flex: none;
  align-items: center;
  color: var(--c-primary);
  font-size: 15px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-offset: 6px;
}

.home-week-link:hover {
  color: var(--c-primary-hover);
}

/* Date line */
.home-date {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
  margin: 10px 0 0;
  color: var(--c-text-2);
  font-size: 16px;
  line-height: 1.7;
}

.home-date__dot {
  color: var(--c-text-3);
}

.home-date__week strong {
  color: var(--c-text-1);
  font-weight: 600;
}

/* Teaching-week ruler */
.home-ruler {
  margin: 20px 0 8px;
}

.home-ruler__grid {
  display: grid;
  grid-template-columns: repeat(20, minmax(0, 1fr));
  gap: 4px;
}

.home-ruler__col {
  display: flex;
  min-width: 0;
  flex-direction: column;
}

.home-ruler__tick {
  height: 10px;
  border-radius: 2px;
  background: var(--c-divider);
}

.home-ruler__col--past .home-ruler__tick {
  background: color-mix(in srgb, var(--c-primary) 45%, var(--c-divider));
}

.home-ruler__col--current .home-ruler__tick {
  background: var(--c-primary);
}

.home-ruler__label {
  margin-top: 8px;
  color: var(--c-text-3);
  font-size: 12px;
  line-height: 1;
  text-align: center;
}

.home-ruler__col:first-child .home-ruler__label {
  transform: translateX(-4px);
}

.home-ruler__col:last-child .home-ruler__label {
  transform: translateX(4px);
}

/* Today list */
.home-today__list {
  margin: 18px 0 0;
  padding: 0;
  list-style: none;
}

.home-today__item {
  display: grid;
  grid-template-columns: 88px minmax(0, 1fr) auto;
  align-items: center;
  gap: 16px;
  padding: 18px 0;
  border-top: 1px solid var(--c-divider);
}

.home-today__item--first {
  padding-inline: 14px;
  border-top-color: transparent;
  border-radius: 10px;
  background: var(--c-primary-soft);
}

.home-today__section {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.home-today__section-line {
  display: flex;
  align-items: baseline;
  gap: 4px;
}

.home-today__section-num {
  color: var(--c-text-1);
  font-size: 20px;
  font-weight: 600;
  line-height: 1.2;
}

.home-today__section-unit {
  color: var(--c-text-2);
  font-size: 15px;
}

.home-today__first {
  color: var(--c-primary);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.home-today__course {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.home-today__name {
  color: var(--c-text-1);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.home-today__teacher {
  color: var(--c-text-2);
  font-size: 15px;
  line-height: 1.6;
}

.home-today__plate {
  display: inline-flex;
  align-items: baseline;
  gap: 8px;
  padding: 3px 10px;
  border: 1px solid var(--c-text-2);
  border-radius: 6px;
  white-space: nowrap;
}

.home-today__item--first .home-today__plate {
  border-color: var(--c-primary);
  background: var(--c-surface);
}

.home-today__plate-label {
  color: var(--c-text-2);
  font-size: 13px;
}

.home-today__plate-code {
  color: var(--c-text-1);
  font-size: 18px;
  font-weight: 600;
}

.home-today__unavailable,
.home-today__ended {
  margin: 18px 0 0;
  color: var(--c-text-2);
  font-size: 16px;
  line-height: 1.7;
}

.home-today__item--skeleton {
  grid-template-columns: 88px minmax(0, 1fr) 88px;
}

.home-skeleton {
  display: block;
  height: 16px;
  border-radius: 6px;
  background: var(--c-surface-sunken);
}

.home-skeleton--short {
  width: 48px;
}

.home-skeleton--plate {
  height: 30px;
}

/* Lower two-column area */
.home-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 280px;
  gap: 40px;
  align-items: start;
  margin-top: 36px;
}

.home-main {
  min-width: 0;
}

.home-layout--single {
  grid-template-columns: minmax(0, 1fr);
}

/* Still-to-do checklist */
.home-todo {
  margin-bottom: 40px;
}

.home-todo__title {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin: 0 0 4px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--c-border);
  color: var(--c-text-1);
  font-size: 22px;
  font-weight: 600;
  letter-spacing: -0.01em;
}

.home-todo__count {
  color: var(--c-text-2);
  font-size: 14px;
  font-weight: 400;
}

.home-todo__list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.home-todo__row {
  display: grid;
  grid-template-columns: 22px minmax(0, 1fr) auto;
  align-items: center;
  gap: 14px;
  padding: 14px 2px;
  border-bottom: 1px solid var(--c-divider);
}

.home-todo__row--skeleton {
  grid-template-columns: 22px minmax(0, 1fr);
}

.home-todo__ring {
  width: 20px;
  height: 20px;
  border: 1.6px solid var(--c-text-3);
  border-radius: 50%;
}

.home-skeleton--dot {
  width: 20px;
  height: 20px;
  border-radius: 50%;
}

.home-todo__body {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.home-todo__item-title {
  color: var(--c-text-1);
  font-size: 16px;
  line-height: 1.5;
  text-decoration: none;
}

.home-todo__item-title:hover {
  color: var(--c-primary);
}

.home-todo__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  color: var(--c-text-2);
  font-size: 13px;
}

.home-todo__tag {
  padding: 2px 8px;
  border-radius: 6px;
  background: var(--c-surface-sunken);
  color: var(--c-text-2);
  font-size: 12px;
  font-weight: 600;
}

.home-todo__action {
  display: inline-flex;
  min-height: 36px;
  align-items: center;
  padding: 0 14px;
  border-radius: 8px;
  background: var(--c-primary);
  color: var(--c-on-primary);
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
}

.home-todo__action:hover {
  background: var(--c-primary-hover);
}

/* Campus entry listings */
.home-entries__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.home-entries__title {
  margin: 0;
  color: var(--c-text-1);
  font-size: 22px;
  font-weight: 600;
  letter-spacing: -0.01em;
}

.home-entries__count {
  color: var(--c-text-3);
  font-size: 14px;
}

.home-entries__empty {
  margin: 0;
  padding: 24px 0;
  color: var(--c-text-3);
  font-size: 15px;
}

.home-entries__groups {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.home-entries__group-title {
  margin: 0 0 12px;
  color: var(--c-text-2);
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.home-entries {
  margin-top: 40px;
}

.home-entries__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 12px;
}

.home-entry {
  display: flex;
  min-width: 0;
  flex-direction: row;
  align-items: center;
  gap: 14px;
  padding: 14px 16px;
  border: 1px solid var(--c-border);
  border-radius: 14px;
  background: var(--c-surface);
  color: inherit;
  text-decoration: none;
  transition: border-color 0.15s ease, transform 0.15s ease;
}

.home-entry:hover {
  border-color: color-mix(in srgb, var(--c-primary) 42%, var(--c-border));
  transform: translateY(-1px);
}

.home-entry__plate {
  display: flex;
  width: 44px;
  height: 44px;
  flex: none;
  align-items: center;
  justify-content: center;
  border-radius: 10px;
  background: var(--c-primary-soft);
  color: var(--c-primary);
}

.home-entry__icon {
  width: 22px;
  height: 22px;
  stroke-width: 1.6;
}

.home-entry__body {
  display: flex;
  flex: 1;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
}

.home-entry__name {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: var(--c-text-1);
  font-size: 16px;
  font-weight: 600;
  line-height: 1.5;
}

.home-entry__arrow {
  width: 15px;
  height: 15px;
  flex: none;
  color: var(--c-text-3);
}

.home-entry__desc {
  display: -webkit-box;
  overflow: hidden;
  color: var(--c-text-2);
  font-size: 14px;
  line-height: 1.6;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

/* Side rail keeps the existing real card balance and notices */
.home-aside {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 28px;
}

.home-aside__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.home-aside__label {
  margin: 0 0 4px;
  color: var(--c-text-3);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.06em;
}

.home-aside__more {
  color: var(--c-primary);
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}

.home-links {
  display: flex;
  flex-direction: column;
}

.home-row {
  display: flex;
  min-height: 50px;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 0 2px;
  border-bottom: 1px solid var(--c-divider);
  color: var(--c-text-1);
  font-size: 16px;
  font-weight: 400;
  text-decoration: none;
}

.home-row:hover .home-link__title,
.home-row:hover .home-row__label {
  color: var(--c-primary);
}

.home-row__label {
  min-width: 0;
  color: var(--c-text-2);
  font-size: 15px;
  transition: color 0.14s ease;
}

.home-link__title {
  overflow-wrap: anywhere;
}

.home-link__chevron {
  flex: none;
  color: var(--c-text-3);
  font-size: 20px;
  line-height: 1;
}

.home-row--balance {
  min-height: 58px;
}

.home-row__balance {
  color: var(--c-text-1);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
}

.home-row__unit {
  margin-left: 2px;
  color: var(--c-text-2);
  font-size: 15px;
  font-weight: 400;
}

.home-notice {
  align-items: flex-start;
  padding-block: 10px;
}

.home-notice__body {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
  padding-top: 2px;
}

.home-notice__time {
  color: var(--c-text-3);
  font-size: 13px;
}

.home-search:focus-within {
  border-color: color-mix(in srgb, var(--c-primary) 55%, var(--c-border));
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--c-primary) 14%, transparent);
}

.home-search__clear:focus-visible,
.home-cat:focus-visible,
.home-entry:focus-visible,
.home-todo__action:focus-visible,
.home-todo__item-title:focus-visible,
.home-week-link:focus-visible,
.home-aside__more:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}

@media (max-width: 900px) {
  .home-layout {
    grid-template-columns: minmax(0, 1fr);
    gap: 0;
  }

  .home-aside {
    padding-top: 28px;
    border-top: 1px solid var(--c-border);
  }
}

@media (max-width: 759px) {
  .home-page {
    padding-bottom: 40px;
  }

  .home-brand {
    margin-bottom: 18px;
  }

  .home-brand__name {
    font-size: 20px;
  }

  .home-brand__line {
    font-size: 14px;
  }

  .home-search {
    margin-bottom: 14px;
  }

  .home-search__input {
    min-height: 48px;
  }

  .home-today {
    padding: 20px;
    border-radius: 16px;
  }

  .home-today__head {
    flex-direction: column;
    gap: 4px;
    align-items: stretch;
  }

  .home-week-link {
    min-height: 34px;
    align-self: flex-start;
  }

  .home-headline {
    font-size: 24px;
  }

  .home-today__item {
    grid-template-columns: 72px minmax(0, 1fr);
    gap: 12px;
  }

  .home-today__item--skeleton {
    grid-template-columns: 72px minmax(0, 1fr);
  }

  .home-today__plate {
    grid-column: 2;
    justify-self: start;
  }

  .home-layout {
    margin-top: 28px;
  }

  .home-todo {
    margin-bottom: 32px;
  }

  .home-todo__title,
  .home-entries__title {
    font-size: 20px;
  }

  .home-todo__row {
    grid-template-columns: 22px minmax(0, 1fr) auto;
  }

  .home-entries__grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .home-entry {
    flex-direction: row;
    align-items: center;
    gap: 14px;
  }

  .home-entry__plate {
    width: 40px;
    height: 40px;
    flex: none;
  }

  .home-entry__body {
    flex: 1;
  }
}

@media (prefers-reduced-motion: reduce) {
  .home-cat,
  .home-entry,
  .home-row__label {
    transition: none;
  }

  .home-entry:hover {
    transform: none;
  }
}
</style>
