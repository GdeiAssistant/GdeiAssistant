<script setup>
import { RouterLink } from 'vue-router'
import { onMounted, onActivated, onDeactivated, onUnmounted, ref, computed } from 'vue'
import { useI18n } from 'vue-i18n'
import {
  BarChart3, CalendarDays, Camera, ClipboardCheck, CreditCard, Database,
  Dumbbell, GraduationCap, Heart, HeartHandshake, Languages, Library, MapPin, MessagesSquare,
  ChevronRight, Package, Search, ShoppingBag, Truck, X
} from 'lucide-vue-next'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import SeasonalAccent from '@/components/ui/SeasonalAccent.vue'
import LingnanScene from '@/components/scenery/LingnanScene.vue'
import WeekRuler from '@/components/ui/WeekRuler.vue'
import CampusLife from '@/components/home/CampusLife.vue'
import { supportsFeature } from '@/services/schoolAccess'
import { ALL_FEATURES, getLocalizedFeatures } from '@/constants/features'
import { featureGroupOf } from '@/constants/featureGroups'
import { migrateLegacyFeatureConfig, USER_FEATURES_MIGRATION_KEY, USER_FEATURES_STORAGE_KEY } from '@/constants/featureVisibility'
import { getSchedule, getSectionTimes } from '@/api/schedule'
import request from '@/utils/request'
import { useLatestRequest } from '@/composables/useLatestRequest'
import { messageUnread, refreshMessageUnread } from '@/composables/useMessageUnread'
import {
  campusDayKey, campusDayMonthLabel, campusWeekdayLabel, delayUntilCampusTimeMs, getCachedSectionTimes,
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
const todayState = ref('loading') // loading | ready | week-unknown | unavailable | failed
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

// A school without a timetable gets no course card.
const hasSchedule = supportsFeature('schedule')

async function loadTodayCourses() {
  if (!hasSchedule) {
    todayDate.value = new Date()
    return
  }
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
      // Week 0 means the school's current week is unknown and every course was returned.
      todayState.value = week === 0 && res.data.scheduleList?.length ? 'week-unknown' : 'unavailable'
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
      supportsFeature('card') ? request.get('/card/info', { skipErrorTip: true }) : null,
      request.get('/information/announcement/start/0/size/2', { skipErrorTip: true })
    ])
    if (cardRes.status === 'fulfilled' && cardRes.value?.data) {
      const payload = cardRes.value.data?.data ?? cardRes.value.data
      if (payload && typeof payload === 'object') {
        cardSummary.value = payload
      }
    }
    if (noticeRes.status === 'fulfilled' && Array.isArray(noticeRes.value?.data)) {
      recentNotices.value = noticeRes.value.data.slice(0, 2)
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
    if (!supportsFeature(feature.id)) return false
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

const query = ref('')
const entries = computed(() => filterEntries(visibleFeatures.value, 'all', query.value))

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

const weekdayLabel = computed(() => campusWeekdayLabel(todayDate.value, locale.value))
const todayLabel = computed(() => campusDayMonthLabel(todayDate.value, locale.value))
const entriesRef = ref(null)

function showAllEntries() {
  entriesRef.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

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

const cardBalance = computed(() => {
  const value = cardSummary.value?.cardBalance
  if (value === undefined || value === null || value === '') return null
  return value
})

const showGlance = computed(() => showChecklist.value || cardBalance.value !== null || recentNotices.value.length > 0)
</script>

<template>
  <div class="home-page">
    <section class="home-hero">
      <div class="home-hero__sky">
        <LingnanScene class="home-hero__scene" fade />
        <SeasonalAccent />
      </div>
      <div class="home-hero__inner">
        <div class="home-day">
          <p class="home-weekday display-serif">{{ weekdayLabel }}</p>
          <p class="home-date">
            <span>{{ todayLabel }}</span>
            <span v-if="scheduleWeek" class="home-date__week">
              {{ $t('home.weekPrefix') }}<strong class="tabular-num">{{ scheduleWeek }}</strong>{{ $t('home.weekSuffix', { total: WEEK_TOTAL }) }}
            </span>
          </p>
          <WeekRuler v-if="scheduleWeek" class="home-ruler" :week="scheduleWeek" :total="WEEK_TOTAL" />
        </div>

        <section v-if="hasSchedule" class="home-today" :aria-busy="todayState === 'loading'">
          <div class="home-today__head">
            <p class="home-today__eyebrow">{{ todayEyebrow }}</p>
            <RouterLink to="/schedule" class="home-week-link">{{ $t('home.openWeek') }}</RouterLink>
          </div>
          <h1
            v-if="todayState === 'ready'"
            id="home-today-title"
            class="home-headline"
            :class="{ 'home-headline--statement display-serif': !displayedCourses.length }"
          >{{ headline }}</h1>
          <span v-else-if="todayState === 'loading'" class="home-headline-skeleton" aria-hidden="true"></span>

          <AppLoadFailed v-if="todayState === 'failed'" compact @retry="loadTodayCourses" />

          <ul v-else-if="todayState === 'loading' && todayCourses.length === 0" class="home-today__list" aria-hidden="true">
            <li v-for="n in 2" :key="n" class="home-today__item--skeleton">
              <span class="home-skeleton"></span>
              <span class="home-skeleton home-skeleton--short"></span>
            </li>
          </ul>

          <p v-else-if="todayState === 'week-unknown'" class="home-today__unavailable">{{ $t('home.todayWeekUnknown') }}</p>
          <p v-else-if="todayState === 'unavailable'" class="home-today__unavailable">{{ $t('home.todayUnavailable') }}</p>
          <p v-else-if="nextClassSelection.status === 'all-ended'" class="home-today__ended">{{ $t('home.todayAllEndedDesc') }}</p>

          <ol v-else-if="displayedCourses.length" class="home-today__list">
            <li
              v-for="(course, idx) in displayedCourses"
              :key="course.key"
              class="home-today__item"
              :class="{ 'home-today__item--first': idx === 0, 'home-today__item--long': course.name.length > 14 }"
            >
              <span class="home-today__name">{{ course.name }}</span>
              <span v-if="roomPlate(course.location)" class="home-today__plate">
                <span class="home-today__plate-label">{{ roomPlate(course.location).label || $t('home.roomLabel') }}</span>
                <span class="home-today__plate-code">{{ roomPlate(course.location).code }}</span>
              </span>
              <span class="home-today__detail">
                <span class="home-today__section-num tabular-num">{{ $t('home.sectionText', { range: sectionLabel(course) }) }}</span>
                <span v-if="course.teacher" class="home-today__teacher">{{ course.teacher }}</span>
                <span v-if="idx === 0 && nextClassSelection.status === 'fallback'" class="home-today__first">{{ firstCourseBadge }}</span>
              </span>
            </li>
          </ol>
        </section>
      </div>
    </section>

    <div class="home-body">
      <div v-if="showGlance" class="home-glance">
        <div class="home-counts">
          <section v-if="showChecklist" class="home-todo" :aria-busy="todoState === 'loading'" aria-labelledby="home-todo-title">
          <h2 id="home-todo-title" class="sr-only">{{ $t('home.todoTitle') }}</h2>
          <div v-if="todoState === 'loading'" class="home-todo__list" aria-hidden="true">
            <span v-for="n in 3" :key="n" class="home-skeleton home-skeleton--count"></span>
          </div>
          <ul v-else class="home-todo__list">
            <li v-for="item in checklist" :key="item.key">
              <RouterLink :to="item.to" class="home-count home-count--todo">
                <strong class="home-count__value display-serif tabular-num">{{ item.count }}</strong>
                <span class="home-count__label">{{ item.title }}</span>
              </RouterLink>
            </li>
          </ul>
        </section>

          <RouterLink v-if="cardBalance !== null" to="/card" class="home-count">
            <strong class="home-count__value display-serif tabular-num">{{ cardBalance }}</strong>
            <span class="home-count__label">{{ $t('home.cardBalanceLabel') }}</span>
          </RouterLink>
        </div>

        <section v-if="recentNotices.length" class="home-notices" aria-labelledby="home-notices-title">
          <h2 id="home-notices-title" class="home-notices__title">{{ $t('home.railNoticeTitle') }}</h2>
          <RouterLink
            v-for="notice in recentNotices"
            :key="notice.id"
            :to="notice.id ? `/info/announcements/${notice.id}` : '/info'"
            class="home-notice"
          >
            <span class="home-notice__text">{{ notice.title }}</span>
            <ChevronRight :size="16" aria-hidden="true" />
          </RouterLink>
          <RouterLink to="/info/announcements" class="home-notices__more">{{ $t('home.todayMore') }}</RouterLink>
        </section>
      </div>

      <CampusLife v-if="featuresConfig" :feature-ids="visibleFeatures.map((feature) => feature.id)" @view-all="showAllEntries" />

      <section ref="entriesRef" class="home-entries" aria-labelledby="home-entries-title">
        <div class="home-entries__head">
          <h2 id="home-entries-title" class="home-entries__title display-serif">{{ $t('home.entriesTitle') }}</h2>
          <form class="home-search" role="search" @submit.prevent>
            <Search :size="18" aria-hidden="true" />
            <input
              v-model="query"
              class="home-search__input"
              type="search"
              :aria-label="$t('home.searchLabel')"
              :placeholder="$t('home.searchPlaceholder')"
            />
            <button v-if="query" type="button" class="home-search__clear" :aria-label="$t('home.searchClear')" @click="query = ''">
              <X :size="16" aria-hidden="true" />
            </button>
          </form>
        </div>
        <p v-if="entries.length === 0" class="home-entries__empty">{{ $t('home.entriesEmpty') }}</p>
        <div v-else class="home-entries__groups">
          <section v-for="section in entrySections" :key="section.id" class="home-entries__group">
            <h3 class="home-entries__group-title">{{ section.title }}</h3>
            <div class="home-entries__grid">
              <RouterLink v-for="entry in section.items" :key="entry.id" :to="entry.path" class="home-entry home-link">
                <component :is="entry.icon" class="home-entry__icon" :size="22" :stroke-width="1.6" aria-hidden="true" />
                <span>{{ entry.title }}</span>
              </RouterLink>
            </div>
          </section>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.home-hero {
  position: relative;
  min-height: 600px;
  overflow: hidden;
}

.home-hero__sky { position: absolute; inset: 0; overflow: hidden; }

.home-hero__scene {
  --water-height: clamp(48px, 5vw, 72px);
  --rams-x: 32%;
  --sun-x: 45%;
  --sun-y: 16%;
}

.home-hero__inner {
  position: relative;
  display: flex;
  max-width: 1200px;
  align-items: flex-start;
  justify-content: space-between;
  gap: 40px;
  margin: 0 auto;
  padding: 116px 40px 0;
}

.home-weekday {
  margin: 0;
  color: var(--c-text-1);
  font-size: clamp(56px, 6.6vw, 92px);
  line-height: 1.12;
}

.home-date {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 18px;
  margin: 12px 0 0;
  color: var(--c-text-1);
  font-size: 17px;
}

.home-ruler { margin-top: 14px; }

/* Concave corners follow the begonia-shaped panes of Lingnan windows. */
.home-today {
  --notch: 12px;
  width: min(430px, 46%);
  flex: none;
  padding: 24px 32px 22px;
  background: var(--c-surface);
  -webkit-mask: radial-gradient(circle at 0 0, #0000 var(--notch), #000 calc(var(--notch) + 0.7px)) 0 0 / 51% 51% no-repeat, radial-gradient(circle at 100% 0, #0000 var(--notch), #000 calc(var(--notch) + 0.7px)) 100% 0 / 51% 51% no-repeat, radial-gradient(circle at 0 100%, #0000 var(--notch), #000 calc(var(--notch) + 0.7px)) 0 100% / 51% 51% no-repeat, radial-gradient(circle at 100% 100%, #0000 var(--notch), #000 calc(var(--notch) + 0.7px)) 100% 100% / 51% 51% no-repeat;
  mask: radial-gradient(circle at 0 0, #0000 var(--notch), #000 calc(var(--notch) + 0.7px)) 0 0 / 51% 51% no-repeat, radial-gradient(circle at 100% 0, #0000 var(--notch), #000 calc(var(--notch) + 0.7px)) 100% 0 / 51% 51% no-repeat, radial-gradient(circle at 0 100%, #0000 var(--notch), #000 calc(var(--notch) + 0.7px)) 0 100% / 51% 51% no-repeat, radial-gradient(circle at 100% 100%, #0000 var(--notch), #000 calc(var(--notch) + 0.7px)) 100% 100% / 51% 51% no-repeat;
}

.home-today__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
}

.home-today__eyebrow { margin: 0; color: var(--c-text-1); font-size: 15px; font-weight: 600; }
.home-week-link { display: inline-flex; min-height: 44px; flex: none; align-items: center; margin-block: -12px; font-size: 14px; font-weight: 400; }
.home-week-link:hover { text-decoration: underline; text-underline-offset: 4px; }
.home-headline { margin: 2px 0 0; color: var(--c-text-2); font-size: 14px; font-weight: 400; line-height: 1.6; }
.home-headline--statement { margin-top: 14px; color: var(--c-text-1); font-size: 30px; line-height: 1.35; }
.home-headline-skeleton { display: block; width: 70%; height: 16px; margin-top: 8px; background: var(--c-surface-sunken); }

.home-today__list { margin: 0; padding: 0; list-style: none; }

.home-today__item {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  /* A long course name takes the whole line and the room moves below it. */
  justify-content: space-between;
  gap: 2px 18px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--c-divider);
}

.home-today__item--first { border-top: 0; padding-top: 0; }
.home-today__name { color: var(--c-text-1); font-size: 16px; font-weight: 600; line-height: 1.45; overflow-wrap: anywhere; }
.home-today__plate { display: flex; flex-wrap: wrap; align-items: baseline; gap: 0 8px; }
.home-today__plate-label { color: var(--c-text-2); font-size: 13px; }
.home-today__plate-code { color: var(--c-text-1); font-size: 16px; font-weight: 600; }

.home-today__item--first .home-today__name,
.home-today__item--first .home-today__plate-code {
  font-family: var(--font-display);
  font-size: 30px;
  font-weight: 900;
  line-height: 1.3;
}

.home-today__item--first .home-today__plate-code { color: var(--c-kapok); }
.home-today__item--first.home-today__item--long .home-today__name,
.home-today__item--first.home-today__item--long .home-today__plate-code { font-size: 21px; line-height: 1.45; }

.home-today__detail {
  display: flex;
  width: 100%;
  flex-wrap: wrap;
  gap: 0 14px;
  color: var(--c-text-2);
  font-size: 14px;
}

.home-today__first { color: var(--c-kapok-ink); }
.home-today__unavailable,
.home-today__ended { margin: 14px 0 6px; color: var(--c-text-2); font-size: 15px; line-height: 1.7; }
.home-today__item--skeleton { display: grid; gap: 8px; margin-top: 18px; }

.home-skeleton { display: block; height: 20px; background: var(--c-surface-sunken); }
.home-skeleton--short { width: 45%; height: 14px; }
.home-skeleton--count { width: 88px; height: 58px; }

.home-body {
  display: grid;
  max-width: 1200px;
  gap: 64px;
  margin: 0 auto;
  padding: 34px 40px 0;
}

.home-glance { display: flex; align-items: flex-start; justify-content: space-between; gap: 24px 56px; }
.home-counts { display: flex; flex-wrap: wrap; gap: 24px 52px; }
.home-todo__list { display: flex; flex-wrap: wrap; gap: 24px 52px; margin: 0; padding: 0; list-style: none; }
.home-count { display: block; color: var(--c-text-1); font-weight: 400; }
.home-count__value { display: block; font-size: 34px; line-height: 1.2; }
.home-count--todo .home-count__value { color: var(--c-kapok); }
.home-count__label { color: var(--c-text-2); font-size: 15px; }
.home-count:hover { color: var(--c-text-1); }
.home-count:hover .home-count__label { color: var(--c-primary); text-decoration: underline; text-underline-offset: 4px; }

.home-notices { flex: none; width: 320px; margin-left: auto; }
.home-notices__title { margin: 0 0 4px; color: var(--c-text-1); font-size: 15px; font-weight: 600; }

.home-notice {
  display: flex;
  min-height: 44px;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid var(--c-divider);
  color: var(--c-text-1);
  font-size: 15px;
  font-weight: 400;
}

.home-notice:hover { color: var(--c-primary); }
.home-notice svg { flex: none; color: var(--c-text-3); }
.home-notice__text { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.home-notices__more { display: inline-flex; min-height: 44px; align-items: center; font-size: 14px; font-weight: 400; }

.home-entries { scroll-margin-top: 84px; }
.home-entries__head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 14px 24px; }
.home-entries__title { margin: 0; color: var(--c-text-1); font-size: 26px; line-height: 1.35; }

.home-search {
  display: flex;
  width: 320px;
  max-width: 100%;
  height: 46px;
  align-items: center;
  gap: 10px;
  padding: 0 14px;
  border: 1px solid var(--c-border);
  border-radius: 6px;
  background: var(--c-surface);
  color: var(--c-text-2);
}

.home-search:focus-within { border-color: var(--c-primary); box-shadow: 0 0 0 3px color-mix(in srgb, var(--c-primary) 18%, transparent); }
.home-search__input { min-width: 0; min-height: 44px; flex: 1; border: 0; background: none; font-size: 15px; outline: none; }
.home-search__input::-webkit-search-cancel-button { display: none; }
.home-search__clear { display: grid; width: 32px; height: 32px; place-items: center; border: 0; background: none; color: inherit; cursor: pointer; }
.home-entries__empty { margin: 26px 0 0; color: var(--c-text-2); }

.home-entries__groups { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 40px 56px; margin-top: 24px; }
.home-entries__group-title { margin: 0 0 8px; padding-bottom: 10px; border-bottom: 1px solid var(--c-divider); color: var(--c-text-1); font-size: 16px; font-weight: 600; }
.home-entries__grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 16px; }

.home-entry {
  display: flex;
  min-height: 48px;
  align-items: center;
  gap: 11px;
  color: var(--c-text-1);
  font-size: 15px;
  font-weight: 400;
}

.home-entry__icon { flex: none; color: var(--c-primary); }
.home-entry:hover { color: var(--c-primary); }

@media (max-width: 900px) {
  .home-entries__groups { grid-template-columns: 1fr; gap: 28px; }
  .home-entries__grid { grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); }
}

@media (max-width: 767px) {
  .home-hero { min-height: 0; overflow: visible; }
  .home-hero__scene { --rams-x: 1%; --sun-x: 66%; --sun-y: 30%; }
  .home-hero__sky { bottom: auto; height: 370px; }
  .home-hero__inner { display: block; padding: 68px 0 0; }
  .home-day { min-height: 258px; padding: 0 22px; }
  .home-weekday { font-size: 50px; }
  .home-date { margin-top: 6px; font-size: 15px; }
  .home-ruler { margin-top: 8px; }
  .home-today { width: auto; margin: 0 14px; padding: 18px 22px 16px; }
  .home-today__item--first .home-today__name,
  .home-today__item--first .home-today__plate-code { font-size: 25px; }
  .home-body { gap: 40px; padding: 22px 20px 0; }
  .home-glance { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 18px 10px; }
  .home-counts,
  .home-todo,
  .home-todo__list { display: contents; }
  .home-count__value { font-size: 27px; }
  .home-count__label { font-size: 13px; }
  .home-notices { grid-column: 1 / -1; width: 100%; margin: 4px 0 0; }
  .home-search { width: 100%; }
  .home-entries__grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
