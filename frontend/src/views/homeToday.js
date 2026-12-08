/**
 * 首页「今日课程」数据整理。
 * 课表接口返回整学期课程，column 0-6 对应周一到周日，row 为起始节次（0 起）。
 */

const BEIJING_OFFSET_MS = 8 * 60 * 60 * 1000
const STRICT_CLOCK_RE = /^(\d{2}):(\d{2})$/
export const COURSE_END_TIMER_BUFFER_MS = 50

// Campus day, independent of the browser/device time zone. 0=Monday … 6=Sunday.
export function todayColumn(date = new Date()) {
  const campusDate = new Date(date.getTime() + BEIJING_OFFSET_MS)
  return (campusDate.getUTCDay() + 6) % 7
}

// The timetable header uses the same Beijing-time day as the home page.
export function todayIndex(date = new Date()) {
  return todayColumn(date)
}

export function campusDateLabel(date = new Date(), locale) {
  return new Intl.DateTimeFormat(locale, {
    timeZone: 'Asia/Shanghai', month: 'long', day: 'numeric', weekday: 'long'
  }).format(date)
}

// Beijing calendar date key (`YYYY-MM-DD`), independent of browser time zone.
export function campusDayKey(date = new Date()) {
  const campus = new Date(date.getTime() + BEIJING_OFFSET_MS)
  const year = campus.getUTCFullYear()
  const month = String(campus.getUTCMonth() + 1).padStart(2, '0')
  const day = String(campus.getUTCDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

// Milliseconds elapsed since Beijing midnight (0 .. 86,399,999).
export function campusTimeMsOfDay(date = new Date()) {
  const campus = new Date(date.getTime() + BEIJING_OFFSET_MS)
  return (
    ((campus.getUTCHours() * 60 + campus.getUTCMinutes()) * 60 + campus.getUTCSeconds()) * 1000
    + campus.getUTCMilliseconds()
  )
}

// Milliseconds until `targetMsOfDay` on the same Beijing calendar day, plus a small buffer.
export function delayUntilCampusTimeMs(
  targetMsOfDay,
  now = new Date(),
  bufferMs = COURSE_END_TIMER_BUFFER_MS
) {
  if (!Number.isFinite(targetMsOfDay)) return null
  const remaining = targetMsOfDay - campusTimeMsOfDay(now)
  if (remaining <= 0) return null
  return Math.max(1, remaining) + Math.max(0, bufferMs)
}

// Day-of-month numbers for a Monday–Sunday week in Beijing time.
// `weekOffset` moves the window by whole weeks without touching the device time zone.
export function campusWeekDayNumbers(date = new Date(), weekOffset = 0) {
  const campusDate = new Date(date.getTime() + BEIJING_OFFSET_MS)
  const mondayOffset = (campusDate.getUTCDay() + 6) % 7
  const monday = new Date(campusDate)
  monday.setUTCDate(campusDate.getUTCDate() - mondayOffset + weekOffset * 7)
  return Array.from({ length: 7 }, (_, index) => {
    const day = new Date(monday)
    day.setUTCDate(monday.getUTCDate() + index)
    return day.getUTCDate()
  })
}

function validInteger(value, min, max) {
  return Number.isInteger(value) && value >= min && value <= max
}

function lessonRange(lesson) {
  if (typeof lesson !== 'string') return null
  const range = lesson.match(/(\d+)\s*[-–—~至]\s*(\d+)/)
  if (range) return { start: Number(range[1]), end: Number(range[2]) }
  const single = lesson.match(/(\d+)/)
  if (single) return { start: Number(single[1]), end: Number(single[1]) }
  return null
}

/**
 * 1-based first/last section for a course row. `row` is the 0-based start period.
 * Falls back to the lesson label when the API omitted scheduleLength.
 * @returns {{ start: number, end: number }|null}
 */
export function sectionRange(course) {
  if (!course || typeof course !== 'object') return null
  const row = course.row ?? (validInteger(course.position, 0, 69) ? Math.floor(course.position / 7) : null)
  const length = validInteger(course.scheduleLength, 1, 5) ? course.scheduleLength : null

  if (validInteger(row, 0, 9)) {
    const parsed = length == null ? lessonRange(course.lesson ?? course.scheduleLesson) : null
    const span = length ?? (parsed && parsed.start === row + 1 ? parsed.end - parsed.start + 1 : 1)
    return { start: row + 1, end: Math.min(12, row + span) }
  }
  return lessonRange(course.lesson ?? course.scheduleLesson)
}

/**
 * Split a location such as "教学楼 D202" into a small building label and a big room code.
 * A location without a space is all code; the caller then shows a generic room label.
 */
export function roomPlate(location) {
  const text = typeof location === 'string' ? location.trim() : ''
  if (!text) return null
  const cut = text.search(/\s+\S+$/)
  if (cut <= 0) return { label: '', code: text }
  return { label: text.slice(0, cut).trim(), code: text.slice(cut).trim() }
}

/** Section numbers as shown on the door plate, e.g. "1–2" or "5". */
export function sectionLabel(course) {
  const range = sectionRange(course)
  if (!range) return ''
  return range.start === range.end ? String(range.start) : `${range.start}–${range.end}`
}

/** First class of the day, used for the emphasised row. */
export function firstCourse(courses) {
  return Array.isArray(courses) && courses.length > 0 ? courses[0] : null
}

export function isFirstCourse(courses, course) {
  return Boolean(course) && firstCourse(courses) === course
}

/**
 * One-sentence headline for today.
 * @param {Array} courses selected today courses
 * @param {(key: string, params?: object) => string} t i18n translate
 */
export function headlineForCourses(courses, t) {
  const list = Array.isArray(courses) ? courses : []
  const count = list.length
  if (count === 0) return t('home.headlineNone')
  const room = String(list[0]?.location ?? '').trim()
  if (count === 1) return room ? t('home.headlineOneClassIn', { room }) : t('home.headlineOneClass')
  return room ? t('home.headlineClassesIn', { count, room }) : t('home.headlineClasses', { count })
}

function parseSectionClock(raw) {
  if (typeof raw !== 'string') return null
  const trimmed = raw.trim()
  const match = STRICT_CLOCK_RE.exec(trimmed)
  if (!match) return null
  const hours = Number(match[1])
  const minutes = Number(match[2])
  if (hours > 23 || minutes > 59) return null
  return { text: trimmed, ms: (hours * 60 + minutes) * 60 * 1000 }
}

/**
 * Extracts valid period clocks (`number -> { start, end }`) for the response's `defaultCampus`,
 * or null if unavailable or empty.
 */
export function defaultCampusPeriodClocks(sectionTimes) {
  if (!sectionTimes || typeof sectionTimes !== 'object') return null
  const campusId = typeof sectionTimes.defaultCampus === 'string' ? sectionTimes.defaultCampus.trim() : ''
  if (!campusId || !Array.isArray(sectionTimes.campuses)) return null
  const campus = sectionTimes.campuses.find((item) => item && item.id === campusId)
  if (!campus || !Array.isArray(campus.periods)) return null
  const periods = new Map()
  for (const period of campus.periods) {
    if (!period || !Number.isInteger(period.number) || period.number < 1) continue
    const start = parseSectionClock(period.start)
    const end = parseSectionClock(period.end)
    if (start && end && start.ms < end.ms) {
      periods.set(period.number, { start, end })
    }
  }
  return periods.size > 0 ? periods : null
}

function orderTodayCourses(courses) {
  return courses
    .map((course, index) => ({
      course,
      index,
      start: sectionRange(course)?.start ?? Number.MAX_SAFE_INTEGER,
      row: Number.isInteger(course?.row) ? course.row : Number.MAX_SAFE_INTEGER,
      position: Number.isInteger(course?.position) ? course.position : Number.MAX_SAFE_INTEGER
    }))
    .sort((a, b) => a.start - b.start || a.row - b.row || a.position - b.position || a.index - b.index)
    .map((item) => item.course)
}

function resolveCourseTimes(course, periods) {
  const range = sectionRange(course)
  if (!range || range.start > range.end) return null
  for (let period = range.start; period <= range.end; period += 1) {
    if (!periods.has(period)) return null
  }
  const start = periods.get(range.start).start
  const end = periods.get(range.end).end
  if (!(start.ms < end.ms)) return null
  return { course, start, end }
}

function fallbackSelection(ordered, periods) {
  // Keep the first course's start time when it is known.
  const range = periods ? sectionRange(ordered[0]) : null
  const startTime = range ? periods.get(range.start)?.start.text ?? null : null
  return {
    status: 'fallback',
    course: ordered[0],
    startTime,
    endTime: null,
    remainingCourses: ordered.slice(1),
    nextReevaluationMs: null
  }
}

/**
 * Selects "下一节课": the first of today's courses (in section order) whose last period
 * ends after `now` (Beijing time, independent of browser time zone).
 *
 * - Empty course list -> status `no-courses`.
 * - Missing/failed `sectionTimes`, missing default campus, or any period in any course's span
 *   lacking a configured time -> status `fallback` (first course of today) for the whole card.
 * - All courses have ended (`end <= now`) -> status `all-ended`.
 */
export function selectNextTodayClass(courses, sectionTimes, now = new Date()) {
  const list = Array.isArray(courses) ? courses : []
  if (list.length === 0) {
    return {
      status: 'no-courses',
      course: null,
      startTime: null,
      endTime: null,
      remainingCourses: [],
      nextReevaluationMs: null
    }
  }

  const ordered = orderTodayCourses(list)
  const periods = defaultCampusPeriodClocks(sectionTimes)
  if (!periods) return fallbackSelection(ordered, null)

  const timedCourses = []
  for (const course of ordered) {
    const resolved = resolveCourseTimes(course, periods)
    if (!resolved) return fallbackSelection(ordered, periods)
    timedCourses.push(resolved)
  }

  const nowMs = campusTimeMsOfDay(now)
  const nextIndex = timedCourses.findIndex((item) => item.end.ms > nowMs)
  if (nextIndex < 0) {
    return {
      status: 'all-ended',
      course: null,
      startTime: null,
      endTime: null,
      remainingCourses: [],
      nextReevaluationMs: null
    }
  }

  const nextItem = timedCourses[nextIndex]
  const upcoming = timedCourses.filter((item) => item.end.ms > nowMs)
  const nextReevaluationMs = upcoming.reduce(
    (earliest, item) => Math.min(earliest, item.end.ms),
    nextItem.end.ms
  )
  const remainingCourses = timedCourses
    .slice(nextIndex + 1)
    .filter((item) => item.end.ms > nowMs)
    .map((item) => item.course)

  return {
    status: 'next-class',
    course: nextItem.course,
    startTime: nextItem.start.text,
    endTime: nextItem.end.text,
    remainingCourses,
    nextReevaluationMs
  }
}

/**
 * One-sentence headline for the home course card, aware of next-class and all-ended states.
 */
export function headlineForNextClass(todayCourses, selection, t) {
  if (!selection || selection.status === 'fallback') {
    return headlineForCourses(todayCourses, t)
  }
  if (selection.status === 'no-courses') return t('home.headlineNone')
  if (selection.status === 'all-ended') return t('home.todayAllEnded')
  const count = Array.isArray(todayCourses) ? todayCourses.length : 0
  if (count === 0) return t('home.headlineNone')
  const room = String(selection.course?.location ?? '').trim()
  if (count === 1) {
    return room ? t('home.headlineNextOneClassIn', { room }) : t('home.headlineOneClass')
  }
  return room ? t('home.headlineNextClassesIn', { count, room }) : t('home.headlineClasses', { count })
}

let cachedSectionTimes = null
let inFlightSectionTimes = null

export function getCachedSectionTimes() {
  return cachedSectionTimes
}

export function resetSectionTimesCache() {
  cachedSectionTimes = null
  inFlightSectionTimes = null
}

/**
 * Loads section times with session-level caching.
 * Only a valid usable response is cached; failed or invalid responses are not cached
 * so the next home show/mount retries.
 */
export async function loadSectionTimes(fetcher, options = {}) {
  if (cachedSectionTimes) return cachedSectionTimes
  if (inFlightSectionTimes) return inFlightSectionTimes
  if (typeof fetcher !== 'function') return null

  const requestPromise = Promise.resolve()
    .then(() => fetcher({ skipErrorTip: true, ...options }))
    .then((res) => {
      const data = res?.success ? res.data : null
      if (data && defaultCampusPeriodClocks(data)) {
        cachedSectionTimes = data
        return data
      }
      return null
    })
    .catch(() => null)
    .finally(() => {
      if (inFlightSectionTimes === requestPromise) {
        inFlightSectionTimes = null
      }
    })

  inFlightSectionTimes = requestPromise
  return requestPromise
}

/**
 * @param {Array} scheduleList 课表接口的 scheduleList
 * @param {number} week API返回的真实当前周次
 * @param {number} column 今天的列（0=周一）
 * @returns {Array<{ key: string, name: string, location: string, lesson: string, teacher: string, scheduleLength: number|null, row: number }>|null} null means unavailable metadata.
 */
export function selectTodayCourses(scheduleList, week, column) {
  if (!Array.isArray(scheduleList) || !validInteger(week, 1, 20) || !validInteger(column, 0, 6)) return null
  const courses = []
  for (const course of scheduleList) {
    if (!course || typeof course !== 'object') return null
    if (course.position != null && !validInteger(course.position, 0, 69)) return null
    const courseColumn = course.column ?? (course.position != null ? course.position % 7 : null)
    const row = course.row ?? (course.position != null ? Math.floor(course.position / 7) : null)
    const minWeek = course.minScheduleWeek
    const maxWeek = course.maxScheduleWeek
    if (!validInteger(courseColumn, 0, 6) || !validInteger(row, 0, 9)
      || !validInteger(minWeek, 1, 20) || !validInteger(maxWeek, minWeek, 20)
      || typeof course.scheduleName !== 'string' || !course.scheduleName.trim()) return null
    if (courseColumn !== column || week < minWeek || week > maxWeek) continue
    courses.push({
      key: course.id || `${courseColumn}-${row}-${minWeek}-${maxWeek}-${course.scheduleName}`,
      name: course.scheduleName,
      location: typeof course.scheduleLocation === 'string' ? course.scheduleLocation : '',
      lesson: typeof course.scheduleLesson === 'string' ? course.scheduleLesson : '',
      teacher: typeof course.scheduleTeacher === 'string' ? course.scheduleTeacher : '',
      scheduleLength: validInteger(course.scheduleLength, 1, 5) ? course.scheduleLength : null,
      row
    })
  }
  return courses.sort((a, b) => a.row - b.row)
}
