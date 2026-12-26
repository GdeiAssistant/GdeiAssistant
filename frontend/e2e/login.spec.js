import { test, expect } from '@playwright/test'

test('login page renders with username and password inputs', async ({ page }) => {
  await page.goto('/login')
  await expect(page.locator('input[type="text"]')).toBeVisible()
  await expect(page.locator('input[type="password"]')).toBeVisible()
})

test('redirects to login when not authenticated', async ({ page }) => {
  await page.goto('/home')
  await expect(page).toHaveURL(/login/)
})

for (const width of [390, 1280]) {
  test(`login language can be switched before signing in at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 900 })
    await page.addInitScript(() => {
      localStorage.setItem('gdei_data_source_mode', 'mock')
      localStorage.setItem('locale', 'zh-CN')
    })
    await page.goto('/login')

    // By accessible name: the school picker is a second select in mock mode.
    const languageSelect = page.getByRole('combobox', { name: '语言', exact: true })
    await expect(languageSelect.locator('option')).toHaveCount(6)
    await languageSelect.selectOption('en')
    await expect(page.locator('button.login-submit')).toHaveText('Login')
    await expect(page.locator('html')).toHaveAttribute('lang', 'en')
  })
}
