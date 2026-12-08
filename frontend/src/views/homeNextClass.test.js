import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ref } from 'vue'
import { resetSectionTimesCache } from './homeToday'

const mocks = vi.hoisted(() => ({
  getSchedule: vi.fn(),
  getSectionTimes: vi.fn(),
  requestGet: vi.fn(),
  refreshMessageUnread: vi.fn(),
  messageUnread: {
    interaction: 0,
    service: 0,
    announcement: 0,
    errors: {},
  },
}))

vi.mock('vue-router', () => ({
  RouterLink: RouterLinkStub,
  useRoute: () => ({ query: {} }),
  useRouter: () => ({ push: vi.fn() }),
}))

vi.mock('vue-i18n', () => ({
  useI18n: () => ({
    t: (key, params) => {
      if (key === 'home.nextClassWithTime') return `下一节课 · ${params?.time ?? ''}`
      if (key === 'home.firstTodayWithTime') return `今天第一节 · ${params?.time ?? ''}`
      if (key === 'home.headlineNextOneClassIn') return `今天 1 节课，下一节在${params?.room ?? ''}`
      if (key === 'home.headlineNextClassesIn') return `今天 ${params?.count ?? ''} 节课，下一节在${params?.room ?? ''}`
      if (key === 'home.headlineOneClassIn') return `今天 1 节课，第一节在${params?.room ?? ''}`
      if (key === 'home.headlineClassesIn') return `今天 ${params?.count ?? ''} 节课，第一节在${params?.room ?? ''}`
      return key
    },
    locale: ref('zh-CN'),
  }),
}))

vi.mock('@/api/schedule', () => ({
  getSchedule: mocks.getSchedule,
  getSectionTimes: mocks.getSectionTimes,
}))

vi.mock('@/utils/request', () => ({
  default: { get: mocks.requestGet },
}))

vi.mock('@/composables/useMessageUnread', () => ({
  messageUnread: mocks.messageUnread,
  refreshMessageUnread: mocks.refreshMessageUnread,
}))

import HomeView from './Home.vue'

const SECTION_TIMES = {
  version: '2026.12.07',
  effectiveFrom: '2026-09-01',
  reference: true,
  timeZone: 'Asia/Shanghai',
  defaultCampus: 'haizhu',
  campuses: [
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
      ],
    },
  ],
}

// 2026-10-12 is a Monday (column 0) in Beijing time.
const MONDAY_SCHEDULE = {
  week: 8,
  scheduleList: [
    {
      id: 'm1',
      column: 0,
      row: 0,
      scheduleLength: 2,
      scheduleName: '高等数学',
      scheduleLocation: '教学楼 A201',
      scheduleLesson: '第 1-2 节',
      minScheduleWeek: 1,
      maxScheduleWeek: 16,
    },
    {
      id: 'm2',
      column: 0,
      row: 2,
      scheduleLength: 2,
      scheduleName: '大学英语',
      scheduleLocation: '教学楼 C102',
      scheduleLesson: '第 3-4 节',
      minScheduleWeek: 1,
      maxScheduleWeek: 16,
    },
    {
      id: 'm3',
      column: 0,
      row: 4,
      scheduleLength: 2,
      scheduleName: '数据结构',
      scheduleLocation: '实验楼 B305',
      scheduleLesson: '第 5-6 节',
      minScheduleWeek: 1,
      maxScheduleWeek: 16,
    },
  ],
}

function beijingMonday(hh, mm, ss = 0) {
  return new Date(Date.UTC(2026, 9, 12, hh - 8, mm, ss, 0))
}

function setDocumentVisibility(hidden) {
  Object.defineProperty(document, 'hidden', { configurable: true, value: hidden })
  Object.defineProperty(document, 'visibilityState', {
    configurable: true,
    value: hidden ? 'hidden' : 'visible',
  })
  document.dispatchEvent(new Event('visibilitychange'))
}

function mountHome() {
  return mount(HomeView, {
    global: {
      mocks: {
        $t: (key) => key,
      },
      stubs: {
        RouterLink: RouterLinkStub,
      },
    },
  })
}

beforeEach(() => {
  vi.useFakeTimers()
  resetSectionTimesCache()
  setDocumentVisibility(false)
  for (const value of Object.values(mocks)) {
    if (typeof value === 'function') value.mockReset()
  }
  mocks.getSchedule.mockResolvedValue({ success: true, data: MONDAY_SCHEDULE })
  mocks.getSectionTimes.mockResolvedValue({ success: true, data: SECTION_TIMES })
  mocks.requestGet.mockResolvedValue({ success: true, data: [] })
  mocks.refreshMessageUnread.mockResolvedValue()
})

afterEach(() => {
  setDocumentVisibility(false)
  vi.useRealTimers()
  resetSectionTimesCache()
})

describe('Home.vue next-class presentation and re-evaluation', () => {
  it('shows next class with start time, hides ended courses, and renders ended state with full-timetable link', async () => {
    vi.setSystemTime(beijingMonday(10, 15))
    const wrapper = mountHome()
    await flushPromises()

    expect(wrapper.find('.home-today__eyebrow').text()).toBe('下一节课 · 10:20')
    expect(wrapper.find('#home-today-title').text()).toBe('今天 3 节课，下一节在教学楼 C102')
    expect(wrapper.findAll('.home-today__name').map((el) => el.text())).toEqual(['大学英语', '数据结构'])
    expect(wrapper.find('.home-today__first').text()).toBe('home.nextClassBadge')

    wrapper.unmount()

    vi.setSystemTime(beijingMonday(16, 30))
    const endedWrapper = mountHome()
    await flushPromises()

    expect(endedWrapper.find('.home-today__eyebrow').text()).toBe('home.nextClassTitle')
    expect(endedWrapper.find('#home-today-title').text()).toBe('home.todayAllEnded')
    expect(endedWrapper.find('.home-today__ended').text()).toBe('home.todayAllEndedDesc')
    expect(endedWrapper.findAll('.home-today__item')).toHaveLength(0)
    const weekLink = endedWrapper.findComponent(RouterLinkStub)
    expect(weekLink.exists()).toBe(true)
    expect(weekLink.props('to')).toBe('/schedule')

    endedWrapper.unmount()
  })

  it('schedules a single timer for the earliest upcoming course end and clears it on hidden and unmount', async () => {
    // Two overlapping courses at period 1: one spans periods 1-3 (ends 11:00),
    // the other spans period 1 only (ends 09:10). Earliest upcoming end is 09:10.
    mocks.getSchedule.mockResolvedValue({
      success: true,
      data: {
        week: 8,
        scheduleList: [
          {
            id: 'long',
            column: 0,
            row: 0,
            scheduleLength: 3,
            scheduleName: '三节连排',
            scheduleLocation: '教学楼 A101',
            minScheduleWeek: 1,
            maxScheduleWeek: 16,
          },
          {
            id: 'short',
            column: 0,
            row: 0,
            scheduleLength: 1,
            scheduleName: '单节讨论',
            scheduleLocation: '教学楼 A102',
            minScheduleWeek: 1,
            maxScheduleWeek: 16,
          },
          {
            id: 'afternoon',
            column: 0,
            row: 4,
            scheduleLength: 2,
            scheduleName: '数据结构',
            scheduleLocation: '实验楼 B305',
            minScheduleWeek: 1,
            maxScheduleWeek: 16,
          },
        ],
      },
    })

    vi.setSystemTime(beijingMonday(9, 0))
    const wrapper = mountHome()
    await flushPromises()

    expect(wrapper.findAll('.home-today__name').map((el) => el.text())).toEqual([
      '三节连排',
      '单节讨论',
      '数据结构',
    ])
    expect(vi.getTimerCount()).toBe(1)

    // Advance to 09:10:00.050 (earliest upcoming end: 单节讨论 ends)
    await vi.advanceTimersByTimeAsync(10 * 60 * 1000 + 50)
    await flushPromises()
    expect(wrapper.findAll('.home-today__name').map((el) => el.text())).toEqual(['三节连排', '数据结构'])
    expect(vi.getTimerCount()).toBe(1)

    // Advance to 11:00:00.050 (三节连排 ends -> 数据结构 becomes next class at 14:30)
    await vi.advanceTimersByTimeAsync(110 * 60 * 1000 + 50)
    await flushPromises()
    expect(wrapper.find('.home-today__eyebrow').text()).toBe('下一节课 · 14:30')
    expect(wrapper.findAll('.home-today__name').map((el) => el.text())).toEqual(['数据结构'])
    expect(vi.getTimerCount()).toBe(1)

    // Hiding the page clears the timer; showing it again reschedules it.
    setDocumentVisibility(true)
    expect(vi.getTimerCount()).toBe(0)
    setDocumentVisibility(false)
    await flushPromises()
    expect(vi.getTimerCount()).toBe(1)

    // Unmounting clears the timer.
    wrapper.unmount()
    expect(vi.getTimerCount()).toBe(0)
  })

  it('shows the known first-course start time on the fallback badge', async () => {
    // Periods 5-6 have no time, so the whole card falls back to the first course,
    // whose start time (period 1, 08:30) is still known.
    const partialTimes = {
      ...SECTION_TIMES,
      campuses: SECTION_TIMES.campuses.map((campus) => ({
        ...campus,
        periods: campus.periods.filter((period) => period.number !== 5 && period.number !== 6),
      })),
    }
    mocks.getSectionTimes.mockResolvedValueOnce({ success: true, data: partialTimes })

    vi.setSystemTime(beijingMonday(7, 0))
    const wrapper = mountHome()
    await flushPromises()

    expect(wrapper.find('.home-today__eyebrow').text()).toBe('home.nextClassTitle')
    expect(wrapper.find('.home-today__first').text()).toBe('今天第一节 · 08:30')
    wrapper.unmount()
  })

  it('retries a failed section-times fetch on the next show and upgrades out of fallback', async () => {
    mocks.getSectionTimes
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValueOnce({ success: true, data: SECTION_TIMES })

    vi.setSystemTime(beijingMonday(10, 15))
    const wrapper = mountHome()
    await flushPromises()

    // Initial failure falls back to first class of today.
    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.home-today__eyebrow').text()).toBe('home.nextClassTitle')
    expect(wrapper.find('.home-today__first').text()).toBe('home.firstToday')
    expect(wrapper.findAll('.home-today__name').map((el) => el.text())).toEqual([
      '高等数学',
      '大学英语',
      '数据结构',
    ])
    expect(vi.getTimerCount()).toBe(1)

    // Hide then show again -> retries section-times and switches to next-class mode.
    setDocumentVisibility(true)
    setDocumentVisibility(false)
    await flushPromises()

    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(2)
    expect(wrapper.find('.home-today__eyebrow').text()).toBe('下一节课 · 10:20')
    expect(wrapper.find('.home-today__first').text()).toBe('home.nextClassBadge')
    expect(wrapper.findAll('.home-today__name').map((el) => el.text())).toEqual(['大学英语', '数据结构'])
    expect(vi.getTimerCount()).toBe(1)

    wrapper.unmount()
  })

  it('reuses a successful section-times response across remounts and visibility changes', async () => {
    vi.setSystemTime(beijingMonday(10, 15))
    const first = mountHome()
    await flushPromises()
    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(1)
    expect(first.find('.home-today__eyebrow').text()).toBe('下一节课 · 10:20')

    // Visibility re-entry reuses cached section-times and re-evaluates time.
    setDocumentVisibility(true)
    vi.setSystemTime(beijingMonday(12, 30))
    setDocumentVisibility(false)
    await flushPromises()
    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(1)
    expect(mocks.getSchedule).toHaveBeenCalledTimes(1)
    expect(first.find('.home-today__eyebrow').text()).toBe('下一节课 · 14:30')
    expect(first.findAll('.home-today__name').map((el) => el.text())).toEqual(['数据结构'])

    first.unmount()

    // Remounting Home reuses the session-cached section-times without re-fetching it.
    const second = mountHome()
    await flushPromises()
    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(1)
    expect(second.find('.home-today__eyebrow').text()).toBe('下一节课 · 14:30')
    second.unmount()
  })

  it('reloads schedule when visibility returns after a Beijing date rollover', async () => {
    vi.setSystemTime(beijingMonday(9, 0))
    const wrapper = mountHome()
    await flushPromises()
    expect(mocks.getSchedule).toHaveBeenCalledTimes(1)

    // Hide tab, advance past Beijing midnight into Tuesday 2026-10-13 09:00, then return.
    setDocumentVisibility(true)
    vi.setSystemTime(new Date(Date.UTC(2026, 9, 13, 1, 0, 0, 0)))
    setDocumentVisibility(false)
    await flushPromises()

    expect(mocks.getSchedule).toHaveBeenCalledTimes(2)
    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })
  function deferred() {
    let resolve
    const promise = new Promise((r) => { resolve = r })
    return { promise, resolve }
  }

  it('retries section-times on show even while the schedule is still loading', async () => {
    const schedule = deferred()
    mocks.getSchedule.mockReturnValue(schedule.promise)
    mocks.getSectionTimes
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValueOnce({ success: true, data: SECTION_TIMES })

    vi.setSystemTime(beijingMonday(10, 15))
    const wrapper = mountHome()
    await flushPromises()
    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(1)

    setDocumentVisibility(true)
    setDocumentVisibility(false)
    await flushPromises()
    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(2)

    schedule.resolve({ success: true, data: MONDAY_SCHEDULE })
    await flushPromises()
    expect(wrapper.find('.home-today__eyebrow').text()).toBe('下一节课 · 10:20')
    expect(wrapper.findAll('.home-today__name').map((el) => el.text())).toEqual(['大学英语', '数据结构'])
    wrapper.unmount()
  })

  it('reloads today courses when a section-times retry finishes after Beijing midnight', async () => {
    const retry = deferred()
    mocks.getSectionTimes
      .mockRejectedValueOnce(new Error('network down'))
      .mockReturnValueOnce(retry.promise)

    vi.setSystemTime(beijingMonday(23, 59, 58))
    const wrapper = mountHome()
    await flushPromises()
    expect(mocks.getSchedule).toHaveBeenCalledTimes(1)
    expect(wrapper.findAll('.home-today__name')).toHaveLength(3)

    setDocumentVisibility(true)
    setDocumentVisibility(false)
    await flushPromises()
    expect(mocks.getSectionTimes).toHaveBeenCalledTimes(2)

    // Tuesday 00:00:02 Beijing (no courses on Tuesday in the fixture).
    vi.setSystemTime(new Date(Date.UTC(2026, 9, 12, 16, 0, 2, 0)))
    retry.resolve({ success: true, data: SECTION_TIMES })
    await flushPromises()

    expect(mocks.getSchedule).toHaveBeenCalledTimes(2)
    expect(wrapper.findAll('.home-today__name')).toHaveLength(0)
    expect(wrapper.find('#home-today-title').text()).toBe('home.headlineNone')
    wrapper.unmount()
  })

  it('rolls over at Beijing midnight while visible in all-ended and no-courses states', async () => {
    vi.setSystemTime(beijingMonday(22, 0))
    const ended = mountHome()
    await flushPromises()
    expect(ended.find('#home-today-title').text()).toBe('home.todayAllEnded')
    expect(vi.getTimerCount()).toBe(1)
    expect(mocks.getSchedule).toHaveBeenCalledTimes(1)

    await vi.advanceTimersByTimeAsync(2 * 60 * 60 * 1000 + 1000)
    await flushPromises()
    expect(mocks.getSchedule).toHaveBeenCalledTimes(2)
    expect(ended.find('#home-today-title').text()).toBe('home.headlineNone')
    expect(vi.getTimerCount()).toBe(1)

    setDocumentVisibility(true)
    expect(vi.getTimerCount()).toBe(0)
    setDocumentVisibility(false)
    await flushPromises()
    ended.unmount()
    expect(vi.getTimerCount()).toBe(0)

    // No courses at all today: still one midnight timer.
    mocks.getSchedule.mockResolvedValue({ success: true, data: { week: 8, scheduleList: [] } })
    vi.setSystemTime(beijingMonday(9, 0))
    const empty = mountHome()
    await flushPromises()
    expect(vi.getTimerCount()).toBe(1)
    const before = mocks.getSchedule.mock.calls.length
    await vi.advanceTimersByTimeAsync(15 * 60 * 60 * 1000 + 1000)
    await flushPromises()
    expect(mocks.getSchedule.mock.calls.length).toBe(before + 1)
    empty.unmount()
  })
})
