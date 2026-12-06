import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  applyThemePreference,
  getFontScaleStep,
  getThemeMode,
  initTheme,
  setFontScaleStep,
  setThemeMode
} from './theme'

function mockMatchMedia(matches = false) {
  const addEventListener = vi.fn()
  window.matchMedia = vi.fn().mockReturnValue({
    matches,
    addEventListener
  })
  return { addEventListener }
}

describe('theme preferences', () => {
  beforeEach(() => {
    localStorage.clear()
    delete document.documentElement.dataset.theme
    delete document.documentElement.dataset.accent
    document.documentElement.style.fontSize = ''
    mockMatchMedia(false)
  })

  it('defaults to system theme mode and resolves against prefers-color-scheme', () => {
    expect(getThemeMode()).toBe('system')

    applyThemePreference()
    expect(document.documentElement.dataset.theme).toBe('light')

    mockMatchMedia(true)
    applyThemePreference('system')
    expect(document.documentElement.dataset.theme).toBe('dark')
  })

  it('initializes theme mode, font scale, and system listener, and drops the legacy accent attribute', () => {
    localStorage.setItem('theme', 'dark')
    localStorage.setItem('gdei-theme-accent', 'kapok')
    localStorage.setItem('font_scale_step', '2')
    document.documentElement.dataset.accent = 'kapok'

    const { addEventListener } = mockMatchMedia(false)
    initTheme()

    expect(getThemeMode()).toBe('dark')
    expect(document.documentElement.dataset.theme).toBe('dark')
    expect(document.documentElement.dataset.accent).toBeUndefined()
    // The inline boot script in index.html clears the legacy storage key once per load (covered by e2e).
    expect(document.documentElement.hasAttribute('data-accent')).toBe(false)
    expect(document.documentElement.style.fontSize).toBe(`${16 * 1.15}px`)
    expect(addEventListener).toHaveBeenCalledWith('change', expect.any(Function))
  })

  it('applies explicit mode via applyThemePreference and persists setThemeMode and font scale', () => {
    applyThemePreference('light')
    expect(document.documentElement.dataset.theme).toBe('light')
    expect(document.documentElement.dataset.accent).toBeUndefined()

    setThemeMode('dark')
    expect(getThemeMode()).toBe('dark')
    expect(document.documentElement.dataset.theme).toBe('dark')

    setFontScaleStep(3)
    expect(getFontScaleStep()).toBe(3)
    expect(document.documentElement.style.fontSize).toBe(`${16 * 1.3}px`)
  })
})
