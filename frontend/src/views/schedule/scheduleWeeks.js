import { computed, ref } from 'vue'
import { campusWeekDayNumbers } from '../homeToday'
import { assignCoursePairs, blockGridRow } from './courseColors'
import { createWeekOptions } from './scheduleContent'

/**
 * `week: 0` from GET /schedule means the school calendar is unknown and the list holds
 * every course of the term. The picker uses the same value for its "All weeks" option.
 */
export const ALL_WEEKS = 0
const LANE_GAP_PX = 2

export function isAllWeeks(week) {
  return week === ALL_WEEKS
}

export function courseColumn(course) {
  return course.column != null ? course.column : (course.position || 0) % 7
}

export function courseRow(course) {
  return course.row != null ? course.row : Math.floor((course.position || 0) / 7)
}

/** Courses shown for `week`; the all-weeks view keeps every course. */
export function filterCoursesForWeek(list, week) {
  if (!Array.isArray(list)) return []
  if (isAllWeeks(week)) return list.slice()
  return list.filter(
    (s) => s.minScheduleWeek != null && s.maxScheduleWeek != null && week >= s.minScheduleWeek && week <= s.maxScheduleWeek
  )
}

/** Week picker entries; "All weeks" comes first only when the server cannot tell the current week. */
export function createWeekPickerOptions(t, includeAllWeeks) {
  const weeks = createWeekOptions(t)
  return includeAllWeeks ? [{ label: t('schedule.allWeeks'), value: ALL_WEEKS }, ...weeks] : weeks
}

/** Default first/last week for a new custom course. */
export function defaultCustomWeek(week) {
  return Number.isInteger(week) && week >= 1 && week <= 20 ? week : 1
}

/** Short week range such as "1–8 周", or '' when the course has no week bounds. */
export function courseWeekRange(course, t) {
  if (!course || course.minScheduleWeek == null || course.maxScheduleWeek == null) return ''
  return t('schedule.weekRangeShort', { start: course.minScheduleWeek, end: course.maxScheduleWeek })
}

/**
 * Side-by-side lanes for courses whose periods overlap on the same day, so no card covers another.
 * @returns {Map<object, { lane: number, lanes: number }>}
 */
export function overlapLanes(courses) {
  const lanes = new Map()
  const byColumn = new Map()
  for (const course of Array.isArray(courses) ? courses : []) {
    const column = courseColumn(course)
    if (!byColumn.has(column)) byColumn.set(column, [])
    byColumn.get(column).push(course)
  }
  for (const list of byColumn.values()) {
    const items = list
      .map((course, index) => {
        const start = courseRow(course)
        return { course, index, start, end: start + (course.scheduleLength || 1) - 1 }
      })
      .sort((a, b) => a.start - b.start || a.index - b.index)
    let cluster = []
    let laneEnds = []
    let clusterEnd = -1
    const closeCluster = () => {
      for (const item of cluster) lanes.set(item.course, { lane: item.lane, lanes: laneEnds.length })
      cluster = []
      laneEnds = []
    }
    for (const item of items) {
      if (item.start > clusterEnd) closeCluster()
      let lane = laneEnds.findIndex((end) => end < item.start)
      if (lane < 0) lane = laneEnds.push(item.end) - 1
      else laneEnds[lane] = item.end
      item.lane = lane
      cluster.push(item)
      clusterEnd = Math.max(clusterEnd, item.end)
    }
    closeCluster()
  }
  return lanes
}

function laneStyle(placement) {
  if (!placement || placement.lanes < 2) return {}
  const { lane, lanes } = placement
  const width = `((100% - ${LANE_GAP_PX * (lanes + 1)}px) / ${lanes})`
  return {
    justifySelf: 'start',
    paddingInline: '6px',
    width: `calc${width}`,
    marginLeft: `calc(${LANE_GAP_PX}px + ${lane} * (${width} + ${LANE_GAP_PX}px))`
  }
}

/**
 * Week state of the timetable page: which week is shown, the server's current week (anchor for
 * day dates and "today"), and the all-weeks view used when the current week is unknown.
 */
export function useScheduleWeek(scheduleResult, t) {
  const currentWeek = ref(1)
  // Real current week from the server; null while unknown, so no dates are derived from it.
  const serverWeek = ref(null)
  // True once the server answered an unspecified-week request with `week: 0`.
  const weekUnknown = ref(false)

  const showsAllWeeks = computed(() => isAllWeeks(currentWeek.value))
  const filteredList = computed(() => filterCoursesForWeek(scheduleResult.value?.scheduleList, currentWeek.value))
  // Pairs come from the whole term, so a course keeps its colour from week to week.
  const coursePairs = computed(() => assignCoursePairs(scheduleResult.value?.scheduleList))
  const lanes = computed(() => (showsAllWeeks.value ? overlapLanes(filteredList.value) : null))
  const dayDateNumbers = computed(() => (serverWeek.value == null
    ? Array(7).fill('')
    : campusWeekDayNumbers(new Date(), currentWeek.value - serverWeek.value)))
  const isCurrentWeek = computed(() => serverWeek.value != null && currentWeek.value === serverWeek.value)
  const weekPickerOptions = computed(() => createWeekPickerOptions(t, weekUnknown.value))
  const weekTitle = computed(() => {
    if (!scheduleResult.value) return t('schedule.pageTitle')
    return showsAllWeeks.value
      ? t('schedule.pageTitleAllWeeks')
      : t('schedule.pageTitleWithWeek', { week: currentWeek.value })
  })
  const emptyTitle = computed(() => t(showsAllWeeks.value ? 'schedule.emptyAllWeeks' : 'schedule.empty'))

  /** Records a successful response; `requestedWeek` is null when no week was asked for. */
  function applyWeek(week, requestedWeek) {
    if (requestedWeek == null && week != null) {
      if (isAllWeeks(week)) weekUnknown.value = true
      else serverWeek.value = week
    }
    if (week != null) currentWeek.value = week
  }

  function getCourseStyle(course) {
    const pair = coursePairs.value.get(String(course.scheduleName ?? '').trim()) ?? 1
    return {
      '--course-bg': `var(--c-course-${pair}-bg)`,
      '--course-ink': `var(--c-course-${pair}-ink)`,
      gridColumn: courseColumn(course) + 2,
      gridRow: blockGridRow(courseRow(course), course.scheduleLength || 1),
      ...laneStyle(lanes.value?.get(course))
    }
  }

  return {
    currentWeek,
    showsAllWeeks,
    filteredList,
    dayDateNumbers,
    isCurrentWeek,
    weekPickerOptions,
    weekTitle,
    emptyTitle,
    applyWeek,
    getCourseStyle
  }
}
