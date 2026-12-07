import { test, expect } from './fixtures.js'

const MOCK_USERNAME = 'gdeiassistant'
const MOCK_PASSWORD = 'gdeiassistant'

test.use({
  viewport: { width: 390, height: 844 }
})

test.beforeEach(async ({ page }) => {
  await page.addInitScript(() => {
    if (!localStorage.getItem('gdei_e2e_initialized')) {
      localStorage.setItem('gdei_data_source_mode', 'mock')
      localStorage.setItem('locale', 'zh-CN')
      localStorage.removeItem('token')
      localStorage.removeItem('mockRuntimeState')
      localStorage.setItem('gdei_e2e_initialized', '1')
    }
  })
})

async function loginAsMockUser(page) {
  await page.goto('/login')
  await expect(page.getByText('本地示例数据')).toBeVisible()
  await expect(page.locator('input[type="text"]')).toHaveValue(MOCK_USERNAME)
  await expect(page.locator('input[type="password"]')).toHaveValue(MOCK_PASSWORD)
  await page.locator('input[type="checkbox"]').first().check()
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/home$/)
  await expect(page.getByRole('heading', { name: '学业', exact: true })).toBeVisible()
}

test.describe('mock 模式 UI smoke', () => {
  test('mock 登录后可以进入首页并看到主入口', async ({ page }) => {
    await loginAsMockUser(page)

    await expect(page.getByRole('heading', { name: '生活服务', exact: true })).toBeVisible()
    await expect(page.getByRole('heading', { name: '校园社交', exact: true })).toBeVisible()
    await expect(page.getByRole('link', { name: '成绩查询' })).toBeVisible()
    await expect(page.getByRole('link', { name: '二手交易' })).toBeVisible()
  })

  test('首页成绩入口可以打开成绩页并渲染 mock 成绩', async ({ page }) => {
    await loginAsMockUser(page)

    await page.getByRole('link', { name: '成绩查询' }).click()

    await expect(page).toHaveURL(/\/grade$/)
    await expect(page.getByText('成绩查询')).toBeVisible()
    await expect(page.getByText('第一学期')).toBeVisible()
    await expect(page.getByText('第二学期')).toBeVisible()
    await expect(page.getByText('高等数学')).toBeVisible()
    await expect(page.getByText('数据结构')).toBeVisible()
  })

  test('消息分类可以打开公告和互动，分类已读同步且互不影响', async ({ page }) => {
    await loginAsMockUser(page)
    await page.goto('/info')
    const categories = page.locator('.message-categories')
    await expect(categories.getByRole('link', { name: '私信', exact: true })).toBeVisible()
    await expect(categories.getByRole('link', { name: '系统公告 6', exact: true })).toBeVisible()
    await expect(categories.getByRole('link', { name: '互动消息 4', exact: true })).toBeVisible()
    await expect(categories.getByRole('link', { name: '服务与系统提醒 2', exact: true })).toBeVisible()
    await expect(page.getByRole('link', { name: '校园新闻', exact: true })).toBeVisible()
    await page.getByRole('link', { name: /系统维护通知/ }).click()
    await expect(page.getByRole('heading', { name: '系统维护通知' })).toBeVisible()
    await page.goto('/info')
    await expect(categories.getByRole('link', { name: '系统公告 5', exact: true })).toBeVisible()
    await categories.getByRole('link', { name: '服务与系统提醒 2', exact: true }).click()
    await expect(page.getByText('你发布的订单已被接单', { exact: false })).toBeVisible()
    await page.getByRole('button', { name: '全部已读', exact: true }).click()
    await page.goto('/info')
    await expect(categories.getByRole('link', { name: '服务与系统提醒', exact: true })).toBeVisible()
    await expect(categories.getByRole('link', { name: '互动消息 4', exact: true })).toBeVisible()
    await categories.getByRole('link', { name: '互动消息 4', exact: true }).click()
    await expect(page.getByText('卖室友互动', { exact: true })).toBeVisible()
  })

  test('二手模块可查看详情并校验发布页空表单提示', async ({ page }) => {
    await loginAsMockUser(page)

    await page.goto('/marketplace/home')

    await expect(page.getByRole('heading', { name: '二手交易' })).toBeVisible()
    await expect(page.getByText('九成新机械键盘')).toBeVisible()

    await page.getByText('九成新机械键盘').click()

    await expect(page).toHaveURL(/\/marketplace\/detail\/101$/)
    await expect(page.getByText('商品详情')).toBeVisible()
    await expect(page.getByText('复制QQ')).toBeVisible()

    await page.goto('/marketplace/publish')

    await expect(page.getByText('发布二手商品')).toBeVisible()
    await page.getByText('完成').click()
    await expect(page.getByText('请至少选择一张图片')).toBeVisible()
    await page.getByRole('button', { name: '确定' }).click()
    await expect(page.getByText('请至少选择一张图片')).not.toBeVisible()
  })

  test('独立功能页在 1440px 显示桌面侧栏与成绩双栏布局，在 390px 恢复移动端布局', async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 })
    await loginAsMockUser(page)

    await page.goto('/grade')
    await expect(page).toHaveURL(/\/grade$/)
    await expect(page.getByText('高等数学')).toBeVisible()

    const sidebar = page.locator('.campus-sidebar')
    await expect(sidebar).toHaveCount(1)
    await expect(sidebar).toBeVisible()
    await expect(sidebar.getByRole('button', { name: '成绩', exact: true })).toBeVisible()
    await expect(sidebar.locator('.campus-sidebar__item--active')).toHaveCount(1)
    await expect(sidebar.locator('.campus-sidebar__item--active')).toContainText('成绩')
    await expect(sidebar.locator('.campus-sidebar__badge')).toBeVisible()

    const summaryCard = page.locator('.grade-summary-card')
    const tableCard = page.locator('.grade-table-card')
    await expect(summaryCard).toBeVisible()
    await expect(summaryCard).toContainText('学期绩点')
    await expect(summaryCard).toContainText('3.72')
    await expect(summaryCard).toContainText('10 学分 · 3 门课程')
    await expect(tableCard).toBeVisible()

    const summaryBox = await summaryCard.boundingBox()
    const tableBox = await tableCard.boundingBox()
    expect(summaryBox.x + summaryBox.width).toBeLessThanOrEqual(tableBox.x + 1)
    expect(summaryBox.width).toBeLessThan(tableBox.width)

    await page.getByRole('tab', { name: '第二学期', exact: true }).click()
    await expect(summaryCard).toContainText('3.65')
    await expect(page.getByText('数据结构')).toBeVisible()

    const sidebarBox = await sidebar.boundingBox()
    const subpageBarBox = await page.locator('.subpage-bar').boundingBox()
    expect(sidebarBox.width).toBeGreaterThanOrEqual(220)
    expect(subpageBarBox.x).toBeGreaterThanOrEqual(sidebarBox.width - 1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

    await page.setViewportSize({ width: 390, height: 844 })
    await expect(sidebar).toHaveCount(0)
    await expect(summaryCard).toHaveCount(0)
    await expect(page.getByText('第一学期')).toBeVisible()
    await expect(page.getByText('第二学期')).toBeVisible()
    await expect(page.getByText('高等数学')).toBeVisible()
    await expect(page.getByText('数据结构')).toBeVisible()
    const mobileBarBox = await page.locator('.subpage-bar').boundingBox()
    expect(mobileBarBox.x).toBe(0)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  })

  test('社区详情页在 1440px 将底部操作栏收进内容列而不覆盖侧栏', async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 })
    await loginAsMockUser(page)

    await page.goto('/express/detail/401')
    await expect(page).toHaveURL(/\/express\/detail\/401$/)

    const sidebar = page.locator('.campus-sidebar')
    const commentBar = page.locator('.express-detail-commentbar')
    await expect(sidebar).toBeVisible()
    await expect(commentBar).toBeVisible()

    const sidebarBox = await sidebar.boundingBox()
    const commentBarBox = await commentBar.boundingBox()
    expect(commentBarBox.x).toBeGreaterThanOrEqual(sidebarBox.x + sidebarBox.width)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  })

  test('校园新闻页在 1440px 显示顶部标签栏与消息侧栏高亮，在 390px 保留底部标签栏', async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 })
    await loginAsMockUser(page)

    await page.goto('/news')
    await expect(page).toHaveURL(/\/news$/)

    const sidebar = page.locator('.campus-sidebar')
    await expect(sidebar).toBeVisible()
    await expect(sidebar.locator('.campus-sidebar__item--active')).toContainText('消息')

    const headerBox = await page.locator('.subpage-bar').boundingBox()
    const tabsLocator = page.locator('.news-tabs')
    const scrollLocator = page.locator('.news-page__scroll')
    const desktopTabsBox = await tabsLocator.boundingBox()
    const desktopScrollBox = await scrollLocator.boundingBox()

    await expect(tabsLocator.locator('img')).toHaveCount(0)
    await expect(tabsLocator.locator('button[role="tab"]')).toHaveCount(4)
    expect(desktopTabsBox.y).toBeGreaterThanOrEqual(headerBox.y + headerBox.height - 1)
    expect(desktopTabsBox.y + desktopTabsBox.height).toBeLessThanOrEqual(desktopScrollBox.y + 1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)

    await page.setViewportSize({ width: 390, height: 844 })
    await expect(sidebar).toBeHidden()
    const mobileTabsBox = await tabsLocator.boundingBox()
    const mobileScrollBox = await scrollLocator.boundingBox()
    expect(mobileTabsBox.y).toBeGreaterThanOrEqual(mobileScrollBox.y + mobileScrollBox.height - 1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  })
})
