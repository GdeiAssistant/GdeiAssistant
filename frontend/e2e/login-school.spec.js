import { test, expect } from '@playwright/test'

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
      localStorage.removeItem('gdei_login_school')
      localStorage.setItem('gdei_e2e_initialized', '1')
    }
  })
})

test('mock 模式可选择示例学校并登录进入首页', async ({ page }) => {
  await page.goto('/login')
  const schoolSelect = page.getByRole('combobox', { name: '学校', exact: true })
  await expect(schoolSelect).toBeVisible()
  await expect(schoolSelect).toHaveValue('gdei')
  await expect(schoolSelect.locator('option')).toHaveText(['广东第二师范学院', 'Example University · 实验性'])
  await expect(page.getByText('该校目前仅支持登录。')).toHaveCount(0)

  await schoolSelect.selectOption({ label: 'Example University · 实验性' })
  await expect(page.getByText('该校目前仅支持登录。')).toBeVisible()

  await expect(page.locator('input[type="text"]')).toHaveValue('gdeiassistant')
  await page.locator('input[type="checkbox"]').first().check()
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/home$/)
  // This school only supports login, so the home page offers the community and no timetable.
  await expect(page.getByRole('heading', { name: '校园社交', exact: true })).toBeVisible()
  await expect(page.getByRole('heading', { name: '学业', exact: true })).toHaveCount(0)
  await expect(page.locator('.home-today')).toHaveCount(0)
  expect(await page.evaluate(() => localStorage.getItem('gdei_login_school'))).toBe('example')
})
