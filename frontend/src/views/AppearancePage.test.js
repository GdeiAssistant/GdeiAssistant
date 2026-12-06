import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import { setThemeMode } from '@/theme'
import AppearancePage from './AppearancePage.vue'

vi.mock('vue-i18n', () => ({
  useI18n: () => ({
    t: (key) => key,
    locale: { value: 'zh-CN' }
  })
}))

vi.mock('@/i18n', () => ({
  setLocale: vi.fn()
}))

describe('AppearancePage theme synchronization', () => {
  beforeEach(() => {
    localStorage.clear()
    delete document.documentElement.dataset.theme
    window.matchMedia = vi.fn().mockReturnValue({ matches: false, addEventListener: vi.fn() })
  })

  it('syncs active theme selection when setThemeMode runs externally and renders no accent picker', async () => {
    setThemeMode('light')
    const wrapper = mount(AppearancePage, {
      global: {
        mocks: {
          $router: { back: vi.fn() }
        }
      }
    })

    expect(wrapper.findAll('.accent-option')).toHaveLength(0)

    const themeButtons = () => wrapper.findAll('.theme-option')
    expect(themeButtons()).toHaveLength(3)
    expect(themeButtons()[1].attributes('aria-checked')).toBe('true')
    expect(themeButtons()[2].attributes('aria-checked')).toBe('false')

    setThemeMode('dark')
    await nextTick()
    await Promise.resolve()

    expect(themeButtons()[1].attributes('aria-checked')).toBe('false')
    expect(themeButtons()[2].attributes('aria-checked')).toBe('true')
    expect(themeButtons()[2].classes()).toContain('option-item--active')

    wrapper.unmount()
  })
})

describe('accent picker removal', () => {
  it('the community sidebar no longer renders accent buttons', async () => {
    const { readFileSync } = await import('node:fs')
    const { resolve } = await import('node:path')
    const source = readFileSync(resolve(process.cwd(), 'src/layout/AppSidebar.vue'), 'utf8')
    expect(source).not.toMatch(/accent-btn|setThemeAccent|useThemeAccent/)
  })
})
