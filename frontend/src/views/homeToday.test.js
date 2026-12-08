import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  roomPlate,
  campusDateLabel, campusDayKey, campusTimeMsOfDay, campusWeekDayNumbers,
  defaultCampusPeriodClocks, delayUntilCampusTimeMs, firstCourse, getCachedSectionTimes,
  headlineForCourses, headlineForNextClass, isFirstCourse, loadSectionTimes,
  resetSectionTimesCache, sectionLabel, selectNextTodayClass, selectTodayCourses,
  todayColumn, todayIndex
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

const SECTION_TIMES_FIXTURE = {
  version: '2026.12.07',
  effectiveFrom: '2026-09-01',
  reference: true,
  timeZone: 'Asia/Shanghai',
  defaultCampus: 'haizhu',
  campuses: [
    {
      id: 'huadu',
      name: '花都校区',
      periods: [
        { number: 1, start: '08:30', end: '09:10' },
        { number: 5, start: '14:00', end: '14:40' }
      ]
    },
    {
      id: 'haizhu',
      name: '海珠校区',
      periods: [
        { number: 1, start: '08:30', end: '09:10' },
        { number: 2, start: '09:20', end: '10:00' },
        { number: 3, start: '10:20', end: '11:00' },
        { number: 4, start: '11:10', end: '11:50' },
        { number: 5, start: '14:30', end: '15:10' },
        { number: 6, start: '15:20', end: '16:00' },
        { number: 7, start: '16:10', end: '16:50' },
        { number: 8, start: '17:00', end: '17:40' },
        { number: 9, start: '19:00', end: '19:40' },
        { number: 10, start: '19:50', end: '20:30' }
      ]
    }
  ]
}

const sampleCourses = [
  { key: 'c1', name: '高等数学', location: '教学楼 A201', row: 0, scheduleLength: 2 },
  { key: 'c2', name: '大学英语', location: '教学楼 C102', row: 2, scheduleLength: 2 },
  { key: 'c3', name: '数据结构', location: '实验楼 B305', row: 4, scheduleLength: 2 }
]

// Helper: build an exact UTC instant for a Beijing wall-clock time on 2026-10-12.
function beijingTime(hh, mm, ss = 0) {
  const utcMs = Date.UTC(2026, 9, 12, hh - 8, mm, ss, 0)
  return new Date(utcMs)
}

describe('selectNextTodayClass', () => {
  it('returns no-courses when today has no courses', () => {
    expect(selectNextTodayClass([], SECTION_TIMES_FIXTURE, beijingTime(9, 0))).toEqual({
      status: 'no-courses',
      course: null,
      startTime: null,
      endTime: null,
      remainingCourses: [],
      nextReevaluationMs: null
    })
  })

  it('picks the first course before the first class starts and keeps later courses as remaining', () => {
    const result = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, beijingTime(8, 0))
    expect(result.status).toBe('next-class')
    expect(result.course.key).toBe('c1')
    expect(result.startTime).toBe('08:30')
    expect(result.endTime).toBe('10:00')
    expect(result.remainingCourses.map((c) => c.key)).toEqual(['c2', 'c3'])
    expect(result.nextReevaluationMs).toBe(10 * 60 * 60 * 1000)
  })

  it('keeps the ongoing course as next while now is before its last period end', () => {
    const result = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, beijingTime(9, 59, 59))
    expect(result.status).toBe('next-class')
    expect(result.course.key).toBe('c1')
    expect(result.startTime).toBe('08:30')
    expect(result.endTime).toBe('10:00')
    expect(result.remainingCourses.map((c) => c.key)).toEqual(['c2', 'c3'])
  })

  it('advances to the next course at exact end time and between courses', () => {
    const atExactEnd = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, beijingTime(10, 0, 0))
    expect(atExactEnd.status).toBe('next-class')
    expect(atExactEnd.course.key).toBe('c2')
    expect(atExactEnd.startTime).toBe('10:20')
    expect(atExactEnd.endTime).toBe('11:50')
    expect(atExactEnd.remainingCourses.map((c) => c.key)).toEqual(['c3'])

    const between = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, beijingTime(12, 30))
    expect(between.status).toBe('next-class')
    expect(between.course.key).toBe('c3')
    expect(between.startTime).toBe('14:30')
    expect(between.endTime).toBe('16:00')
    expect(between.remainingCourses).toEqual([])
  })

  it('returns all-ended after the last course ends', () => {
    const atLastEnd = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, beijingTime(16, 0, 0))
    expect(atLastEnd.status).toBe('all-ended')
    expect(atLastEnd.course).toBeNull()
    expect(atLastEnd.remainingCourses).toEqual([])
    expect(atLastEnd.nextReevaluationMs).toBeNull()

    const lateEvening = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, beijingTime(21, 30))
    expect(lateEvening.status).toBe('all-ended')
  })

  it('falls back to first class for the whole card when a multi-period course has a missing middle period', () => {
    const missingPeriod2 = {
      ...SECTION_TIMES_FIXTURE,
      campuses: [
        {
          id: 'haizhu',
          name: '海珠校区',
          periods: SECTION_TIMES_FIXTURE.campuses[0].periods.filter((p) => p.number !== 2)
        }
      ]
    }
    const courses = [
      { key: 'span3', name: '大学物理实验', location: '实验楼 A101', row: 0, scheduleLength: 3 },
      { key: 'c3', name: '数据结构', location: '实验楼 B305', row: 4, scheduleLength: 2 }
    ]
    const result = selectNextTodayClass(courses, missingPeriod2, beijingTime(12, 0))
    expect(result.status).toBe('fallback')
    expect(result.course.key).toBe('span3')
    expect(result.startTime).toBe('08:30')
    expect(result.endTime).toBeNull()
    expect(result.remainingCourses.map((c) => c.key)).toEqual(['c3'])
    expect(result.nextReevaluationMs).toBeNull()
  })

  it('omits the fallback start time only when the first course start period is missing', () => {
    const noPeriod1 = {
      ...SECTION_TIMES_FIXTURE,
      campuses: [{
        id: 'haizhu',
        name: '海珠校区',
        periods: SECTION_TIMES_FIXTURE.campuses[0].periods.filter((p) => p.number !== 1)
      }]
    }
    const courses = [{ key: 'a', name: 'A', location: 'A1', row: 0, scheduleLength: 1 }]
    expect(selectNextTodayClass(courses, noPeriod1, beijingTime(7, 0)).startTime).toBeNull()
  })

  it('falls back to first class when section-times failed or is invalid', () => {
    for (const invalid of [null, undefined, {}, { defaultCampus: 'unknown', campuses: [] }]) {
      const result = selectNextTodayClass(sampleCourses, invalid, beijingTime(15, 0))
      expect(result.status).toBe('fallback')
      expect(result.course.key).toBe('c1')
      expect(result.startTime).toBeNull()
      expect(result.remainingCourses.map((c) => c.key)).toEqual(['c2', 'c3'])
      expect(result.nextReevaluationMs).toBeNull()
    }
  })

  it('uses defaultCampus rather than another campus with different times', () => {
    // At 14:45 Beijing: period 5 on haizhu (defaultCampus) ends at 15:10 (still active),
    // whereas on huadu it ended at 14:40.
    const single = [{ key: 'p5', name: '编译原理', location: 'B202', row: 4, scheduleLength: 1 }]
    const result = selectNextTodayClass(single, SECTION_TIMES_FIXTURE, beijingTime(14, 45))
    expect(result.status).toBe('next-class')
    expect(result.startTime).toBe('14:30')
    expect(result.endTime).toBe('15:10')
  })

  it('computes earliest upcoming end when overlapping courses end in different order', () => {
    const overlapping = [
      { key: 'long', name: '三节连排', location: 'A101', row: 0, scheduleLength: 3 },
      { key: 'short', name: '单节讨论', location: 'A102', row: 0, scheduleLength: 1 }
    ]
    const result = selectNextTodayClass(overlapping, SECTION_TIMES_FIXTURE, beijingTime(8, 45))
    expect(result.status).toBe('next-class')
    expect(result.course.key).toBe('long')
    expect(result.remainingCourses.map((c) => c.key)).toEqual(['short'])
    // short ends at 09:10 even though long ends at 11:00
    expect(result.nextReevaluationMs).toBe((9 * 60 + 10) * 60 * 1000)
  })

  it('uses Beijing time independent of the browser local time zone', () => {
    // 2026-10-12T02:05:00Z is 10:05 in Beijing (between c1 end 10:00 and c2 start 10:20),
    // 02:05 in UTC, and 22:05 (previous day) in America/New_York.
    const instant = new Date('2026-10-12T02:05:00Z')
    const localHoursSpy = vi.spyOn(Date.prototype, 'getHours').mockReturnValue(22)
    const localMinutesSpy = vi.spyOn(Date.prototype, 'getMinutes').mockReturnValue(5)
    const localDaySpy = vi.spyOn(Date.prototype, 'getDay').mockReturnValue(0)
    try {
      const result = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, instant)
      expect(result.status).toBe('next-class')
      expect(result.course.key).toBe('c2')
      expect(result.startTime).toBe('10:20')
      expect(campusDayKey(instant)).toBe('2026-10-12')
      expect(campusTimeMsOfDay(instant)).toBe((10 * 60 + 5) * 60 * 1000)
      expect(delayUntilCampusTimeMs(result.nextReevaluationMs, instant)).toBe((105 * 60) * 1000 + 50)
      expect(localHoursSpy).not.toHaveBeenCalled()
      expect(localMinutesSpy).not.toHaveBeenCalled()
      expect(localDaySpy).not.toHaveBeenCalled()
    } finally {
      localHoursSpy.mockRestore()
      localMinutesSpy.mockRestore()
      localDaySpy.mockRestore()
    }
  })
})

describe('headlineForNextClass', () => {
  const t = (key, params = {}) => {
    const templates = {
      'home.headlineNone': '今天没有课',
      'home.headlineOneClass': '今天 1 节课',
      'home.headlineOneClassIn': '今天 1 节课，第一节在{room}',
      'home.headlineClasses': '今天 {count} 节课',
      'home.headlineClassesIn': '今天 {count} 节课，第一节在{room}',
      'home.headlineNextOneClassIn': '今天 1 节课，下一节在{room}',
      'home.headlineNextClassesIn': '今天 {count} 节课，下一节在{room}',
      'home.todayAllEnded': '今天的课已全部结束'
    }
    return (templates[key] ?? key).replace(/\{(\w+)\}/g, (_, name) => String(params[name] ?? ''))
  }

  it('uses next class room, ended message, or fallback headline per selection status', () => {
    const nextSel = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, beijingTime(10, 15))
    expect(headlineForNextClass(sampleCourses, nextSel, t)).toBe('今天 3 节课，下一节在教学楼 C102')

    const endedSel = selectNextTodayClass(sampleCourses, SECTION_TIMES_FIXTURE, beijingTime(18, 0))
    expect(headlineForNextClass(sampleCourses, endedSel, t)).toBe('今天的课已全部结束')

    const fallbackSel = selectNextTodayClass(sampleCourses, null, beijingTime(18, 0))
    expect(headlineForNextClass(sampleCourses, fallbackSel, t)).toBe('今天 3 节课，第一节在教学楼 A201')
  })
})

describe('loadSectionTimes session cache', () => {
  beforeEach(() => {
    resetSectionTimesCache()
  })

  it('caches a valid response for the session and skips subsequent fetches', async () => {
    const fetcher = vi.fn().mockResolvedValue({ success: true, data: SECTION_TIMES_FIXTURE })
    const first = await loadSectionTimes(fetcher)
    const second = await loadSectionTimes(fetcher)
    expect(first).toEqual(SECTION_TIMES_FIXTURE)
    expect(second).toBe(first)
    expect(getCachedSectionTimes()).toBe(first)
    expect(fetcher).toHaveBeenCalledTimes(1)
    expect(defaultCampusPeriodClocks(first)?.size).toBe(10)
  })

  it('does not cache failed or unusable responses and retries on the next call', async () => {
    const fetcher = vi.fn()
      .mockRejectedValueOnce(new Error('network error'))
      .mockResolvedValueOnce({ success: true, data: {} })
      .mockResolvedValueOnce({ success: true, data: SECTION_TIMES_FIXTURE })

    expect(await loadSectionTimes(fetcher)).toBeNull()
    expect(getCachedSectionTimes()).toBeNull()

    expect(await loadSectionTimes(fetcher)).toBeNull()
    expect(getCachedSectionTimes()).toBeNull()

    const recovered = await loadSectionTimes(fetcher)
    expect(recovered).toEqual(SECTION_TIMES_FIXTURE)
    expect(fetcher).toHaveBeenCalledTimes(3)
    expect(await loadSectionTimes(fetcher)).toBe(recovered)
    expect(fetcher).toHaveBeenCalledTimes(3)
  })
})
