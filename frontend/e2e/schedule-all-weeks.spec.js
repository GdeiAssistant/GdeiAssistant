import { test, expect } from './fixtures.js'

test.beforeEach(async ({ page }) => {
  await page.clock.setFixedTime(new Date('2026-10-14T02:00:00Z'))
  await page.addInitScript(() => {
    if (!localStorage.getItem('gdei_e2e_initialized')) {
      localStorage.setItem('gdei_data_source_mode', 'mock')
      localStorage.setItem('locale', 'zh-CN')
      localStorage.removeItem('token')
      localStorage.removeItem('mockRuntimeState')
      localStorage.removeItem('gdei_login_school')
      localStorage.setItem('gdei_e2e_initialized', '1')
    }
  })
})

async function openTimetable(page, school) {
  await page.goto('/login')
  await page.getByRole('combobox', { name: '学校', exact: true }).selectOption({ label: school })
  await page.locator('input[type="checkbox"]').first().check()
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/home$/)
  await page.goto('/schedule')
}

// Remote mode against a routed API, to pin the exact timetable requests.
async function openRemoteTimetable(page, currentWeek) {
  const queries = []
  await page.addInitScript(() => {
    localStorage.setItem('token', 'synthetic-schedule-contract')
    localStorage.setItem('gdei_data_source_mode', 'remote')
  })
  await page.route(url => url.pathname.startsWith('/api/'), route => {
    const url = new URL(route.request().url())
    let data = {}
    if (url.pathname === '/api/schedule') {
      queries.push(url.search)
      const week = Number(url.searchParams.get('week') || currentWeek)
      data = { week, scheduleList: [{ scheduleName: 'Synthetic', column: 0, row: 0, scheduleLength: 2, position: 0, minScheduleWeek: 1, maxScheduleWeek: 16 }] }
    }
    return route.fulfill({ status: 200, json: { success: true, data } })
  })
  await page.goto('/schedule')
  return queries
}

test.describe('timetable for a school without a term calendar', () => {
  test.use({ viewport: { width: 1280, height: 900 } })

  test('shows every course with week ranges and overlapping courses side by side', async ({ page }) => {
    await openTimetable(page, 'Example University')
    const title = page.locator('.schedule-title__button')
    await expect(title).toHaveText('课表 · 全部周次')
    const courses = page.locator('.schedule-grid .schedule-course')
    await expect(courses).toHaveCount(5)
    await expect(courses.filter({ hasText: '移动应用开发' })).toContainText('1–8 周')
    await expect(courses.filter({ hasText: '软件测试' })).toContainText('9–16 周')
    const first = await courses.filter({ hasText: '移动应用开发' }).boundingBox()
    const second = await courses.filter({ hasText: '软件测试' }).boundingBox()
    expect(second.x).toBeGreaterThanOrEqual(first.x + first.width)
    expect(Math.abs(second.y - first.y)).toBeLessThan(1)
    // No dates or "today" are derived from an unknown week.
    await expect(page.locator('.schedule-dayhead__date')).toHaveText(Array(7).fill(''))
    await expect(page.locator('.schedule-dayhead--today')).toHaveCount(0)
    await expect(page.locator('.schedule-slot--today')).toHaveCount(0)
  })

  test('picking a week filters it and All weeks returns to the full list', async ({ page }) => {
    await openTimetable(page, 'Example University')
    const title = page.locator('.schedule-title__button')
    await expect(title).toHaveText('课表 · 全部周次')
    await title.click()
    const allWeeks = page.getByRole('button', { name: '全部周次', exact: true })
    await expect(allWeeks).toHaveClass(/font-semibold/)
    await page.getByRole('button', { name: '第 9 周', exact: true }).click()
    await expect(title).toHaveText('课表 · 第 9 周')
    const courses = page.locator('.schedule-grid .schedule-course')
    await expect(courses).toHaveCount(3)
    await expect(courses.filter({ hasText: '移动应用开发' })).toHaveCount(0)
    await expect(courses.filter({ hasText: '软件测试' })).not.toContainText('周')
    await expect(page.locator('.schedule-dayhead__date')).toHaveText(Array(7).fill(''))

    await title.click()
    await page.getByRole('button', { name: '全部周次', exact: true }).click()
    await expect(title).toHaveText('课表 · 全部周次')
    await expect(courses).toHaveCount(5)
  })

  test('a new custom course defaults to week 1 in the all-weeks view', async ({ page }) => {
    await openTimetable(page, 'Example University')
    await expect(page.locator('.schedule-grid .schedule-course')).toHaveCount(5)
    await page.getByRole('button', { name: '更多' }).click()
    await page.getByRole('button', { name: '添加自定义课程' }).click()
    await expect(page.locator('label', { hasText: '开始周次' }).locator('xpath=following-sibling::select')).toHaveValue('1')
    await expect(page.locator('label', { hasText: '结束周次' }).locator('xpath=following-sibling::select')).toHaveValue('1')
  })

  test('the default school keeps its current week, dates and no All weeks option', async ({ page }) => {
    await openTimetable(page, '广东第二师范学院')
    const title = page.locator('.schedule-title__button')
    await expect(title).toHaveText('课表 · 第 5 周')
    await expect(page.locator('.schedule-dayhead--today')).toHaveCount(1)
    await expect(page.locator('.schedule-dayhead__date').first()).toHaveText('12')
    await title.click()
    await expect(page.getByRole('button', { name: '全部周次', exact: true })).toHaveCount(0)
  })

  test('requests stay the same for a known current week', async ({ page }) => {
    const queries = await openRemoteTimetable(page, 5)
    const title = page.locator('.schedule-title__button')
    await expect(title).toHaveText('课表 · 第 5 周')
    await title.click()
    await page.getByRole('button', { name: '第 3 周', exact: true }).click()
    await expect(title).toHaveText('课表 · 第 3 周')
    expect(queries).toEqual(['', '?week=3'])
  })

  test('All weeks asks again without a week, a specific week asks for that week', async ({ page }) => {
    const queries = await openRemoteTimetable(page, 0)
    const title = page.locator('.schedule-title__button')
    await expect(title).toHaveText('课表 · 全部周次')
    await title.click()
    await page.getByRole('button', { name: '第 9 周', exact: true }).click()
    await expect(title).toHaveText('课表 · 第 9 周')
    await title.click()
    await page.getByRole('button', { name: '全部周次', exact: true }).click()
    await expect(title).toHaveText('课表 · 全部周次')
    expect(queries).toEqual(['', '?week=9', ''])
  })
})

test.describe('timetable day list on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } })

  test('lists both overlapping Monday courses with their week ranges', async ({ page }) => {
    await openTimetable(page, 'Example University')
    await expect(page.locator('.schedule-title__button')).toHaveText('课表 · 全部周次')
    await expect(page.locator('.schedule-strip__date')).toHaveText(Array(7).fill(''))
    await page.locator('.schedule-strip__day').first().click()
    const rows = page.locator('.schedule-day-row')
    await expect(rows).toHaveCount(2)
    await expect(rows.nth(0)).toContainText('移动应用开发')
    await expect(rows.nth(0)).toContainText('1–8 周')
    await expect(rows.nth(1)).toContainText('软件测试')
    await expect(rows.nth(1)).toContainText('9–16 周')
  })
})
