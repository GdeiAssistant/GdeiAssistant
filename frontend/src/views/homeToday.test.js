import { describe, expect, it } from 'vitest'
import {
  roomPlate,
  campusDateLabel, campusWeekDayNumbers, firstCourse, headlineForCourses, isFirstCourse,
  sectionLabel, selectTodayCourses, todayColumn, todayIndex
} from './homeToday'

const list = [
  { column: 1, row: 4, position: 29, scheduleName: '数据结构', scheduleLocation: 'B305', scheduleLesson: '第 5-6 节', minScheduleWeek: 1, maxScheduleWeek: 16 },
  { column: 1, row: 0, position: 1, scheduleName: '高等数学', scheduleLocation: 'A201', scheduleLesson: '第 1-2 节', minScheduleWeek: 1, maxScheduleWeek: 16 },
  { column: 1, row: 2, position: 15, scheduleName: '毕业设计', scheduleLocation: 'E402', scheduleLesson: '第 3-4 节', minScheduleWeek: 17, maxScheduleWeek: 18 },
  { column: 2, row: 0, position: 2, scheduleName: '离散数学', scheduleLocation: 'C101', scheduleLesson: '第 1-2 节', minScheduleWeek: 1, maxScheduleWeek: 16 }
]

describe('todayColumn', () => {
  it('maps Monday to 0 and Sunday to 6', () => {
    expect(todayColumn(new Date('2026-10-11T16:00:00Z'))).toBe(0)
    expect(todayColumn(new Date('2026-10-18T15:59:59Z'))).toBe(6)
  })

  it('uses the campus day across UTC midnight and the Sunday/Monday boundary', () => {
    expect(todayColumn(new Date('2026-10-11T15:59:59Z'))).toBe(6)
    expect(todayColumn(new Date('2026-10-11T16:00:00Z'))).toBe(0)
    expect(todayColumn(new Date('2026-10-11T23:59:59Z'))).toBe(0)
    expect(todayColumn(new Date('2026-10-12T00:00:00Z'))).toBe(0)
    expect(campusDateLabel(new Date('2026-10-11T16:30:00Z'), 'en')).toContain('Monday')
    expect(campusDateLabel(new Date('2026-10-11T16:30:00Z'), 'en')).toContain('12')
  })
})

describe('selectTodayCourses', () => {
  it('keeps only today and the current week, ordered by section', () => {
    const result = selectTodayCourses(list, 5, 1)
    expect(result.map((c) => c.name)).toEqual(['高等数学', '数据结构'])
    expect(result[0]).toMatchObject({ location: 'A201', lesson: '第 1-2 节' })
  })

  it('falls back to position when row and column are missing', () => {
    const result = selectTodayCourses([{ position: 8, scheduleName: 'X', minScheduleWeek: 1, maxScheduleWeek: 2 }], 1, 1)
    expect(result).toHaveLength(1)
    expect(result[0].row).toBe(1)
  })

  it('keeps unknown course weeks unavailable rather than claiming an empty day', () => {
    expect(selectTodayCourses([{ column: 0, row: 0, scheduleName: 'Y' }], 3, 0)).toBeNull()
  })

  it('keeps missing lists and unknown current weeks unavailable', () => {
    expect(selectTodayCourses(null, 1, 0)).toBeNull()
    for (const week of [null, undefined, 0, -1, 21, '5', NaN]) {
      expect(selectTodayCourses(list, week, 1)).toBeNull()
      expect(selectTodayCourses([], week, 1)).toBeNull()
    }
  })

  it('accepts a real empty timetable and a known day with no matching courses', () => {
    expect(selectTodayCourses([], 5, 0)).toEqual([])
    expect(selectTodayCourses(list, 5, 6)).toEqual([])
  })

  it('rejects missing day/section metadata without inventing position zero', () => {
    const course = { scheduleName: 'Synthetic', minScheduleWeek: 1, maxScheduleWeek: 16 }
    expect(selectTodayCourses([course], 5, 0)).toBeNull()
    expect(selectTodayCourses([{ ...course, row: 0 }], 5, 0)).toBeNull()
    expect(selectTodayCourses([{ ...course, column: 0 }], 5, 0)).toBeNull()
  })

  it('rejects out-of-range and non-integer metadata, including other unknown days', () => {
    for (const patch of [
      { position: -1 }, { position: 70 }, { column: 7 }, { row: 10 }, { row: null, position: null },
      { column: '' }, { minScheduleWeek: null }, { maxScheduleWeek: 0 }, { minScheduleWeek: 17, maxScheduleWeek: 16 }
    ]) {
      expect(selectTodayCourses([{ ...list[0], ...patch }], 5, 0)).toBeNull()
    }
  })

  it('preserves missing lesson/location labels without guessing time or period', () => {
    const [course] = selectTodayCourses([{ position: 8, scheduleName: 'Synthetic', minScheduleWeek: 1, maxScheduleWeek: 16 }], 5, 1)
    expect(course.lesson).toBe('')
    expect(course.location).toBe('')
    expect(course.row).toBe(1)
  })

  it('rejects unknown course names instead of counting a fabricated unnamed course', () => {
    expect(selectTodayCourses([{ ...list[0], scheduleName: null }], 5, 1)).toBeNull()
  })
})

describe('todayIndex', () => {
  it('uses Beijing time when UTC and Beijing are on different days', () => {
    // 2026-10-11T16:30Z is Monday 12 October in Beijing, still Sunday in UTC.
    expect(todayIndex(new Date('2026-10-11T16:30:00Z'))).toBe(0)
    expect(todayIndex(new Date('2026-10-11T15:59:59Z'))).toBe(6)
  })
})

describe('campusWeekDayNumbers', () => {
  it('returns Monday–Sunday dates for the Beijing week', () => {
    expect(campusWeekDayNumbers(new Date('2026-10-11T16:30:00Z'))).toEqual([12, 13, 14, 15, 16, 17, 18])
    expect(campusWeekDayNumbers(new Date('2026-10-31T16:30:00Z'))).toEqual([26, 27, 28, 29, 30, 31, 1])
    expect(campusWeekDayNumbers(new Date('2026-10-11T16:30:00Z'), -1)).toEqual([5, 6, 7, 8, 9, 10, 11])
  })
})

describe('sectionLabel', () => {
  it('derives the section pair from row and scheduleLength', () => {
    expect(sectionLabel({ row: 0, scheduleLength: 2 })).toBe('1–2')
    expect(sectionLabel({ row: 4, scheduleLength: 2 })).toBe('5–6')
    expect(sectionLabel({ row: 4, scheduleLength: 1 })).toBe('5')
    expect(sectionLabel({ position: 8, scheduleLength: 2 })).toBe('2–3')
  })

  it('falls back to the lesson label without inventing a section', () => {
    expect(sectionLabel({ row: 2, lesson: '第 3-4 节' })).toBe('3–4')
    expect(sectionLabel({ lesson: '第 7 节' })).toBe('7')
    expect(sectionLabel({})).toBe('')
  })
})

describe('firstCourse', () => {
  it('finds the first class of the day', () => {
    const courses = [{ key: 'b' }, { key: 'a' }]
    expect(firstCourse(courses)).toBe(courses[0])
    expect(isFirstCourse(courses, courses[0])).toBe(true)
    expect(isFirstCourse(courses, courses[1])).toBe(false)
    expect(firstCourse([])).toBeNull()
    expect(isFirstCourse(null, courses[0])).toBe(false)
  })
})

describe('headlineForCourses', () => {
  const t = (key, params = {}) => {
    const templates = {
      'home.headlineNone': '今天没有课',
      'home.headlineOneClass': '今天 1 节课',
      'home.headlineOneClassIn': '今天 1 节课，第一节在 {room}',
      'home.headlineClasses': '今天 {count} 节课',
      'home.headlineClassesIn': '今天 {count} 节课，第一节在 {room}'
    }
    return (templates[key] ?? key).replace(/\{(\w+)\}/g, (_, name) => String(params[name] ?? ''))
  }

  it('covers no class, one class and two or more classes', () => {
    expect(headlineForCourses([], t)).toBe('今天没有课')
    expect(headlineForCourses([{ location: 'D202' }], t)).toBe('今天 1 节课，第一节在 D202')
    expect(headlineForCourses([{ location: 'D202' }, { location: 'B305' }], t)).toBe('今天 2 节课，第一节在 D202')
  })

  it('leaves the room clause out when the first room is empty', () => {
    expect(headlineForCourses([{ location: '' }], t)).toBe('今天 1 节课')
    expect(headlineForCourses([{ location: '' }, { location: 'B305' }], t)).toBe('今天 2 节课')
  })
})

describe('roomPlate', () => {
  it('splits the building from the room code', () => {
    expect(roomPlate('教学楼 D202')).toEqual({ label: '教学楼', code: 'D202' })
    expect(roomPlate('海珠校区 教学楼 A101')).toEqual({ label: '海珠校区 教学楼', code: 'A101' })
  })
  it('keeps a bare code as the code and skips empty locations', () => {
    expect(roomPlate('D202')).toEqual({ label: '', code: 'D202' })
    expect(roomPlate('  ')).toBeNull()
    expect(roomPlate(undefined)).toBeNull()
  })
})
