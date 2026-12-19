import { test, expect } from './fixtures.js'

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
  await expect(schoolSelect.locator('option')).toHaveText(['广东第二师范学院', 'Example University'])
  await expect(page.getByText('该学校为试验性接入，目前仅支持登录。')).toHaveCount(0)

  await schoolSelect.selectOption({ label: 'Example University' })
  await expect(page.getByText('该学校为试验性接入，目前仅支持登录。')).toBeVisible()

  await expect(page.locator('input[type="text"]')).toHaveValue('gdeiassistant')
  await page.locator('input[type="checkbox"]').first().check()
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/home$/)
  await expect(page.getByRole('heading', { name: '学业', exact: true })).toBeVisible()
  expect(await page.evaluate(() => localStorage.getItem('gdei_login_school'))).toBe('example')
})
