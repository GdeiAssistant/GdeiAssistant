import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { describe, expect, it } from 'vitest'

const stylesDir = dirname(fileURLToPath(import.meta.url))
const css = readFileSync(resolve(stylesDir, 'design-tokens.generated.css'), 'utf8')
const tokens = JSON.parse(readFileSync(resolve(stylesDir, '../../../design/tokens.json'), 'utf8'))

function relativeLuminance(hex) {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const channel = parseInt(hex.slice(i, i + 2), 16) / 255
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function contrastRatio(a, b) {
  const la = relativeLuminance(a)
  const lb = relativeLuminance(b)
  return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05)
}

describe('generated Lingnan A design tokens CSS', () => {
  it('defines the Lingnan A light/dark palette, new roles, and display serif stack', () => {
    const [lightBlock, darkBlock] = css.split('[data-theme="dark"]')
    expect(lightBlock).toBeTruthy()
    expect(darkBlock).toBeTruthy()

    // Core Lingnan A light tokens
    expect(lightBlock).toContain('--c-bg: #FBF4EC;')
    expect(lightBlock).toContain('--c-surface: #F1E7DE;')
    expect(lightBlock).toContain('--c-surface-elevated: #FFFDF9;')
    expect(lightBlock).toContain('--c-text-1: #1E1C19;')
    expect(lightBlock).toContain('--c-text-2: #6F675D;')
    expect(lightBlock).toContain('--c-primary: #2F6B4F;')
    expect(lightBlock).toContain('--c-border: #E4D8CC;')
    expect(lightBlock).toContain('--c-divider: #E4D8CC;')

    // New light roles
    expect(lightBlock).toContain('--c-illustration: #2F6B4F;')
    expect(lightBlock).toContain('--c-kapok: #C8553D;')
    expect(lightBlock).toMatch(/--c-kapok-ink: #[0-9A-F]{6};/)

    // Display-only serif stack
    expect(lightBlock).toContain(
      '--font-display: "Songti SC","Noto Serif CJK SC","Source Han Serif SC",serif;'
    )

    // Core Lingnan A dark tokens
    expect(darkBlock).toContain('--c-bg: #15130F;')
    expect(darkBlock).toContain('--c-surface: #211E19;')
    expect(darkBlock).toContain('--c-surface-elevated: #2A2620;')
    expect(darkBlock).toContain('--c-text-1: #F1E9DC;')
    expect(darkBlock).toContain('--c-text-2: #ADA394;')
    expect(darkBlock).toContain('--c-primary: #7DBF9E;')
    expect(darkBlock).toContain('--c-on-primary: #12231B;')
    expect(darkBlock).toContain('--c-border: #2E2923;')
    expect(darkBlock).toContain('--c-divider: #2E2923;')

    // New dark roles
    expect(darkBlock).toContain('--c-illustration: #7DBF9E;')
    expect(darkBlock).toContain('--c-kapok: #E07A5F;')
    expect(darkBlock).toMatch(/--c-kapok-ink: #[0-9A-F]{6};/)

    // All 8 course color triplets exist in both themes
    for (let i = 1; i <= 8; i += 1) {
      for (const part of ['bg', 'ink', 'stripe']) {
        expect(lightBlock).toContain(`--c-course-${i}-${part}:`)
        expect(darkBlock).toContain(`--c-course-${i}-${part}:`)
      }
    }
  })

  it('contains no selectable accent selectors or accent overrides', () => {
    expect(css).not.toMatch(/data-accent/)
    expect(css).not.toMatch(/\.accent-/)
    expect(css).not.toMatch(/\bbanyan\b|\bhaizhu\b|\bbauhinia\b/i)
    expect(tokens).not.toHaveProperty('accents')
  })

  it('maintains WCAG AA contrast (>= 4.5) for ink, status, primary, kapok-ink, and course roles', () => {
    for (const theme of ['light', 'dark']) {
      const c = (role) => tokens.colors[role][theme]
      expect(contrastRatio(c('on-primary'), c('primary'))).toBeGreaterThanOrEqual(4.5)
      expect(contrastRatio(c('on-primary'), c('primary-hover'))).toBeGreaterThanOrEqual(4.5)
      expect(contrastRatio(c('primary-ink'), c('primary-soft'))).toBeGreaterThanOrEqual(4.5)
      expect(contrastRatio(c('primary-ink'), c('surface'))).toBeGreaterThanOrEqual(4.5)
      expect(contrastRatio(c('on-band'), c('band'))).toBeGreaterThanOrEqual(4.5)
      expect(contrastRatio(c('on-band-muted'), c('band'))).toBeGreaterThanOrEqual(4.5)
      expect(contrastRatio(c('kapok-ink'), c('surface'))).toBeGreaterThanOrEqual(4.5)
      for (const status of ['danger', 'warning', 'success']) {
        expect(contrastRatio(c(`${status}-ink`), c(`${status}-soft`))).toBeGreaterThanOrEqual(4.5)
        expect(contrastRatio(c(`${status}-ink`), c('surface'))).toBeGreaterThanOrEqual(4.5)
      }
      for (const id of Object.keys(tokens.course)) {
        const pair = tokens.course[id]
        expect(contrastRatio(pair.ink[theme], pair.bg[theme])).toBeGreaterThanOrEqual(4.5)
      }
    }
  })

  it('keeps the generated course colours readable (contrast read from the generated CSS)', () => {
    const [lightBlock, darkBlock] = css.split('[data-theme="dark"]')
    const value = (block, name) => {
      const m = block.match(new RegExp(`--${name}:\\s*(#[0-9A-Fa-f]{6})`))
      expect(m, `missing --${name}`).toBeTruthy()
      return m[1]
    }
    for (const block of [lightBlock, darkBlock]) {
      for (const id of Object.keys(tokens.course)) {
        expect(contrastRatio(value(block, `c-course-${id}-ink`), value(block, `c-course-${id}-bg`))).toBeGreaterThanOrEqual(4.5)
      }
      expect(contrastRatio(value(block, 'c-kapok-ink'), value(block, 'c-surface'))).toBeGreaterThanOrEqual(4.5)
    }
  })
})
