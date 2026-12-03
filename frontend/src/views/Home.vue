<script setup>
import { RouterLink } from 'vue-router'
import { onMounted, onActivated, ref, computed } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { ALL_FEATURES, getLocalizedFeatures } from '@/constants/features'
import { getSchedule } from '@/api/schedule'
import request from '@/utils/request'
import { useLatestRequest } from '@/composables/useLatestRequest'
import {
  campusDateLabel, headlineForCourses, sectionLabel, selectTodayCourses, todayColumn,
  roomPlate
} from './homeToday'

const STORAGE_KEY = 'user_features_config'
const MIGRATION_KEY = 'user_features_migrated_v2'
const WEEK_TOTAL = 20

const { t, locale } = useI18n()

const localizedFeatures = computed(() => getLocalizedFeatures(ALL_FEATURES, t))

function migrateFeatureConfig(config) {
  if (!config || typeof config !== 'object') return config
  if (localStorage.getItem(MIGRATION_KEY)) return config

  const oldLibraryIds = ['book', 'collection']
  const oldCardIds = ['cardInfo', 'card']
  const hasOldLibrary = oldLibraryIds.some((k) => k in config)
  const hasOldCard = oldCardIds.some((k) => k in config)

  if (hasOldLibrary) {
    const anyVisible = oldLibraryIds.some((k) => config[k] !== false)
    config['collection'] = anyVisible
    delete config['book']
  }
  if (hasOldCard) {
    const anyVisible = oldCardIds.some((k) => config[k] !== false)
    config['card'] = anyVisible
    delete config['cardInfo']
  }

  localStorage.setItem(STORAGE_KEY, JSON.stringify(config))
  localStorage.setItem(MIGRATION_KEY, '1')
  return config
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

// Load today's schedule silently so failures degrade gracefully into an entry link.
const todayState = ref('loading') // loading | ready | unavailable | failed
const todayCourses = ref([])
const scheduleWeek = ref(null)
const todayDate = ref(new Date())
const todayRequest = useLatestRequest()

const cardSummary = ref(null)
const recentNotices = ref([])

async function loadTodayCourses() {
  const task = todayRequest.begin()
  if (todayCourses.value.length === 0) todayState.value = 'loading'
  try {
    const res = await getSchedule(undefined, { signal: task.signal, skipErrorTip: true })
    if (!task.isCurrent()) return
    const date = new Date()
    todayDate.value = date
    const week = res?.data?.week
    scheduleWeek.value = Number.isInteger(week) ? week : null
    const courses = res?.success && res.data
      ? selectTodayCourses(res.data.scheduleList, week, todayColumn(date))
      : null
    if (courses !== null) {
      todayCourses.value = courses
      todayState.value = 'ready'
    } else {
      todayState.value = 'unavailable'
    }
  } catch (error) {
    if (task.isCurrent() && !error?.cancelled) todayState.value = 'failed'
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

onMounted(() => {
  loadTodayCourses()
  loadEditorialRailData()
})
onActivated(() => {
  loadTodayCourses()
})

const visibleMenuList = computed(() => {
  const config = featuresConfig.value
  return localizedFeatures.value.filter((f) => {
    if (!config || Object.keys(config).length === 0) return f.defaultVisible !== false
    return config[f.id] !== false
  }).map((f) => ({
    id: f.id,
    title: f.name,
    path: f.path,
    type: f.type,
    key: f.key,
  }))
})

const SERVICE_FEATURE_IDS = new Set(['grade', 'schedule', 'cet', 'kaoyan', 'spare', 'collection', 'card', 'pe', 'data', 'evaluate'])
const LIFE_FEATURE_IDS = new Set(['ershou', 'delivery', 'lostandfound', 'secret', 'dating', 'express', 'topic', 'photograph'])

const featureSections = computed(() => {
  const serviceItems = visibleMenuList.value.filter((item) => SERVICE_FEATURE_IDS.has(item.id))
  const lifeItems = visibleMenuList.value.filter((item) => LIFE_FEATURE_IDS.has(item.id))

  return [
    { id: 'service', title: t('home.sectionService'), items: serviceItems },
    { id: 'life', title: t('home.sectionLife'), items: lifeItems }
  ].filter((section) => section.items.length > 0)
})

const todayLabel = computed(() => {
  try {
    return campusDateLabel(todayDate.value, locale.value)
  } catch (_) {
    return ''
  }
})

const headline = computed(() => (
  todayState.value === 'ready' ? headlineForCourses(todayCourses.value, t) : ''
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
</script>

<template>
  <div class="home-redesign">
    <div class="home-redesign__main">
      <section class="home-today" :aria-busy="todayState === 'loading'">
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
          <span class="home-headline-skeleton" aria-hidden="true"></span>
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
          <h1 id="home-today-title" class="home-headline">{{ headline }}</h1>
          <ol v-if="todayCourses.length" class="home-today__list">
            <li
              v-for="(course, idx) in todayCourses"
              :key="course.key"
              class="home-today__item"
              :class="{ 'home-today__item--first': idx === 0 }"
            >
              <span class="home-today__section">
                <span class="home-today__section-line">
                  <span class="home-today__section-num tabular-num">{{ sectionLabel(course) }}</span>
                  <span class="home-today__section-unit">{{ $t('home.sectionUnit') }}</span>
                </span>
                <span v-if="idx === 0" class="home-today__first">{{ $t('home.firstToday') }}</span>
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

        <RouterLink to="/schedule" class="home-week-link">{{ $t('home.openWeek') }}</RouterLink>
      </section>
    </div>

    <aside class="home-aside">
      <section class="home-aside__block">
        <h2 class="home-aside__label">{{ $t('home.todayCardTitle') }}</h2>
        <RouterLink to="/card" class="home-row home-row--balance">
          <span class="home-row__label">{{ $t('home.balanceLabel') }}</span>
          <span class="home-row__balance tabular-num">
            <template v-if="cardBalance !== null">
              {{ cardBalance }}<span class="home-row__unit">{{ $t('card.amountUnit') }}</span>
            </template>
            <template v-else>—</template>
          </span>
        </RouterLink>
      </section>

      <section v-for="section in featureSections" :key="section.id" class="home-aside__block">
        <h2 class="home-aside__label">{{ section.title }}</h2>
        <div class="home-links">
          <RouterLink
            v-for="item in section.items"
            :key="item.id || item.path || item.key"
            :to="item.path"
            class="home-row home-link"
          >
            <span class="home-row__label home-link__title">{{ item.title }}</span>
            <span class="home-link__chevron" aria-hidden="true">›</span>
          </RouterLink>
        </div>
      </section>

      <section v-if="recentNotices.length" class="home-aside__block">
        <div class="home-aside__head">
          <h2 class="home-aside__label">{{ $t('home.railNoticeTitle') }}</h2>
          <RouterLink to="/info" class="home-aside__more">{{ $t('home.todayMore') }}</RouterLink>
        </div>
        <div class="home-links home-links--one">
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

      <div v-if="featureSections.length === 0" class="home-empty">
        {{ $t('home.noFeatures') }}
      </div>
    </aside>
  </div>
</template>

<style scoped>
.home-redesign {
  width: 100%;
  max-width: 1120px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr);
  gap: 56px;
  align-items: start;
  padding: 8px 0 48px;
}

.home-redesign__main {
  min-width: 0;
}

/* Date line */
.home-date {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
  margin: 0 0 18px;
  color: var(--c-text-2);
  font-size: 16px;
  line-height: 1.7;
}

.home-date__dot {
  color: var(--c-text-3);
}

.home-date__week strong {
  color: var(--c-text-1);
  font-size: 17px;
  font-weight: 600;
}

/* Teaching-week ruler */
.home-ruler {
  margin: 0 0 40px;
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

/* Headline */
.home-headline {
  margin: 0 0 12px;
  color: var(--c-text-1);
  font-size: 28px;
  font-weight: 600;
  line-height: 1.4;
  letter-spacing: -0.01em;
}

.home-headline-skeleton {
  display: block;
  width: min(70%, 420px);
  height: 32px;
  margin: 0 0 20px;
  border-radius: 6px;
  background: var(--c-surface-sunken);
}

.home-today__unavailable {
  margin: 0;
  color: var(--c-text-2);
  font-size: 16px;
  line-height: 1.7;
}

/* Today list */
.home-today__list {
  margin: 0;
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

.home-week-link {
  display: inline-flex;
  min-height: 44px;
  align-items: center;
  margin-top: 26px;
  color: var(--c-primary);
  font-size: 16px;
  font-weight: 600;
  text-decoration: underline;
  text-underline-offset: 6px;
}

.home-week-link:hover {
  color: var(--c-primary-hover);
}

/* Aside */
.home-aside {
  display: flex;
  flex-direction: column;
  gap: 28px;
  min-width: 0;
}

.home-aside__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.home-aside__label {
  margin: 0 0 6px;
  color: var(--c-text-3);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.06em;
}

.home-aside__head .home-aside__label {
  margin-bottom: 6px;
}

.home-aside__more {
  color: var(--c-primary);
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}

.home-links {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 32px;
}

.home-links--one {
  grid-template-columns: minmax(0, 1fr);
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

.home-row--balance .home-row__label {
  color: var(--c-text-2);
  font-size: 15px;
}

.home-row__balance {
  color: var(--c-text-1);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
}

.home-row__unit {
  margin-left: 2px;
  font-size: 15px;
  font-weight: 400;
  color: var(--c-text-2);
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

.home-empty {
  color: var(--c-text-3);
  font-size: 15px;
  padding: 24px 0;
}

.home-row:focus-visible,
.home-week-link:focus-visible,
.home-aside__more:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}

@media (max-width: 759px) {
  .home-redesign {
    grid-template-columns: minmax(0, 1fr);
    gap: 32px;
    padding-bottom: 40px;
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

  .home-links {
    grid-template-columns: minmax(0, 1fr);
  }

  .home-aside {
    padding-top: 28px;
    border-top: 1px solid var(--c-border);
  }
}

@media (prefers-reduced-motion: reduce) {
  .home-row__label {
    transition: none;
  }
}
</style>
