/**
 * 首页「今日课程」数据整理。
 * 课表接口返回整学期课程，column 0-6 对应周一到周日，row 为起始节次（0 起）。
 */

// Campus day, independent of the browser/device time zone. 0=Monday … 6=Sunday.
export function todayColumn(date = new Date()) {
  const campusDate = new Date(date.getTime() + 8 * 60 * 60 * 1000)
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

// Day-of-month numbers for a Monday–Sunday week in Beijing time.
// `weekOffset` moves the window by whole weeks without touching the device time zone.
export function campusWeekDayNumbers(date = new Date(), weekOffset = 0) {
  const campusDate = new Date(date.getTime() + 8 * 60 * 60 * 1000)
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
