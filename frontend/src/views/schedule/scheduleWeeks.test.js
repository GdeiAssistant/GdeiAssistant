import { describe, expect, it } from 'vitest'
import { ref } from 'vue'
import {
  ALL_WEEKS,
  courseWeekRange,
  createWeekPickerOptions,
  defaultCustomWeek,
  filterCoursesForWeek,
  isAllWeeks,
  overlapLanes,
  useScheduleWeek
} from './scheduleWeeks'

const messages = {
  'schedule.weekLabel': 'Week {week}',
  'schedule.allWeeks': 'All weeks',
  'schedule.pageTitle': 'Timetable',
  'schedule.pageTitleWithWeek': 'Timetable · Week {week}',
  'schedule.pageTitleAllWeeks': 'Timetable · All weeks',
  'schedule.weekRangeShort': 'Weeks {start}–{end}',
  'schedule.empty': 'No classes this week',
  'schedule.emptyAllWeeks': 'No classes scheduled'
}
const t = (key, params = {}) => (messages[key] ?? key).replace(/\{(\w+)\}/g, (_, name) => String(params[name]))

const early = { scheduleName: 'Early', column: 0, row: 0, scheduleLength: 2, minScheduleWeek: 1, maxScheduleWeek: 8 }
const late = { scheduleName: 'Late', column: 0, row: 0, scheduleLength: 2, minScheduleWeek: 9, maxScheduleWeek: 16 }
const other = { scheduleName: 'Other', column: 2, row: 2, scheduleLength: 2, minScheduleWeek: 1, maxScheduleWeek: 16 }
const unbounded = { scheduleName: 'Unbounded', column: 3, row: 4 }

describe('week-unknown detection and filtering', () => {
  it('treats only week 0 as all weeks', () => {
    expect(isAllWeeks(0)).toBe(true)
    for (const week of [1, 20, null, undefined, '0']) expect(isAllWeeks(week)).toBe(false)
  })

  it('keeps every course in the all-weeks view', () => {
    const list = [early, late, other, unbounded]
    expect(filterCoursesForWeek(list, ALL_WEEKS)).toEqual(list)
    expect(filterCoursesForWeek(null, ALL_WEEKS)).toEqual([])
  })

  it('filters a specific week by the course week range as before', () => {
    expect(filterCoursesForWeek([early, late, other, unbounded], 9)).toEqual([late, other])
    expect(filterCoursesForWeek([early, late, other, unbounded], 17)).toEqual([])
  })
})

describe('week picker and custom-course defaults', () => {
  it('offers All weeks first only when the current week is unknown', () => {
    const known = createWeekPickerOptions(t, false)
    expect(known).toHaveLength(20)
    expect(known[0]).toEqual({ label: 'Week 1', value: 1 })
    const unknown = createWeekPickerOptions(t, true)
    expect(unknown).toHaveLength(21)
    expect(unknown[0]).toEqual({ label: 'All weeks', value: ALL_WEEKS })
    expect(unknown[1]).toEqual({ label: 'Week 1', value: 1 })
  })

  it('defaults custom courses to week 1 when no real week is shown', () => {
    expect(defaultCustomWeek(ALL_WEEKS)).toBe(1)
    expect(defaultCustomWeek(null)).toBe(1)
    expect(defaultCustomWeek(7)).toBe(7)
    expect(defaultCustomWeek(20)).toBe(20)
  })

  it('formats a short week range and skips courses without bounds', () => {
    expect(courseWeekRange(early, t)).toBe('Weeks 1–8')
    expect(courseWeekRange(unbounded, t)).toBe('')
  })
})

describe('overlapLanes', () => {
  it('puts courses sharing periods side by side and leaves single courses alone', () => {
    const lanes = overlapLanes([early, late, other])
    expect(lanes.get(early)).toEqual({ lane: 0, lanes: 2 })
    expect(lanes.get(late)).toEqual({ lane: 1, lanes: 2 })
    expect(lanes.get(other)).toEqual({ lane: 0, lanes: 1 })
  })

  it('reuses a lane once an earlier course has ended', () => {
    const long = { column: 1, row: 0, scheduleLength: 4 }
    const first = { column: 1, row: 0, scheduleLength: 2 }
    const second = { column: 1, row: 2, scheduleLength: 2 }
    const lanes = overlapLanes([long, first, second])
    expect(lanes.get(long)).toEqual({ lane: 0, lanes: 2 })
    expect(lanes.get(first)).toEqual({ lane: 1, lanes: 2 })
    expect(lanes.get(second)).toEqual({ lane: 1, lanes: 2 })
  })
})

describe('useScheduleWeek', () => {
  it('shows all courses without dates or today when the server week is 0', () => {
    const result = ref({ week: 0, scheduleList: [early, late, other] })
    const state = useScheduleWeek(result, t)
    state.applyWeek(0, null)
    expect(state.showsAllWeeks.value).toBe(true)
    expect(state.filteredList.value).toHaveLength(3)
    expect(state.weekTitle.value).toBe('Timetable · All weeks')
    expect(state.emptyTitle.value).toBe('No classes scheduled')
    expect(state.dayDateNumbers.value).toEqual(Array(7).fill(''))
    expect(state.isCurrentWeek.value).toBe(false)
    expect(state.weekPickerOptions.value[0].value).toBe(ALL_WEEKS)
    // The page passes the reactive items of filteredList back in.
    const [shownEarly, shownLate, shownOther] = state.filteredList.value
    expect(state.getCourseStyle(shownEarly)).toMatchObject({ gridColumn: 2, justifySelf: 'start', marginLeft: 'calc(2px + 0 * (((100% - 6px) / 2) + 2px))' })
    expect(state.getCourseStyle(shownLate)).toMatchObject({ gridColumn: 2, marginLeft: 'calc(2px + 1 * (((100% - 6px) / 2) + 2px))' })
    expect(Object.keys(state.getCourseStyle(shownOther))).toEqual(['--course-bg', '--course-ink', 'gridColumn', 'gridRow'])
  })

  it('filters an explicit week chosen from the all-weeks state and keeps the All weeks option', () => {
    const result = ref({ week: 0, scheduleList: [early, late, other] })
    const state = useScheduleWeek(result, t)
    state.applyWeek(0, null)
    result.value = { week: 9, scheduleList: [late, other] }
    state.applyWeek(9, 9)
    expect(state.showsAllWeeks.value).toBe(false)
    expect(state.filteredList.value).toEqual([late, other])
    expect(state.weekTitle.value).toBe('Timetable · Week 9')
    expect(state.dayDateNumbers.value).toEqual(Array(7).fill(''))
    expect(state.isCurrentWeek.value).toBe(false)
    expect(state.weekPickerOptions.value).toHaveLength(21)
  })

  it('keeps the known-week behaviour: anchored dates, current week, no All weeks option, plain card style', () => {
    const result = ref({ week: 5, scheduleList: [early, late, other] })
    const state = useScheduleWeek(result, t)
    state.applyWeek(5, null)
    expect(state.weekTitle.value).toBe('Timetable · Week 5')
    expect(state.filteredList.value).toEqual([early, other])
    expect(state.isCurrentWeek.value).toBe(true)
    expect(state.dayDateNumbers.value.every((day) => Number.isInteger(day))).toBe(true)
    expect(state.weekPickerOptions.value).toHaveLength(20)
    expect(Object.keys(state.getCourseStyle(state.filteredList.value[0]))).toEqual(['--course-bg', '--course-ink', 'gridColumn', 'gridRow'])
  })

  it('shows the plain page title before the first response', () => {
    const state = useScheduleWeek(ref(null), t)
    expect(state.weekTitle.value).toBe('Timetable')
  })
})
