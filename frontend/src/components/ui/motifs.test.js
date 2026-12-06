import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { compileStyle, parse as parseSfc } from '@vue/compiler-sfc'
import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import AppEmpty from './AppEmpty.vue'
import AppMotif from './AppMotif.vue'
import LoginSkyline from './LoginSkyline.vue'
import SeasonalAccent from './SeasonalAccent.vue'
import { EMPTY_CATEGORY_MOTIFS, MOTIF_NAMES } from './motifs.js'

vi.mock('vue-i18n', () => ({
  useI18n: () => ({
    t: (key) => key,
  }),
}))

const here = dirname(fileURLToPath(import.meta.url))
const repoRoot = resolve(here, '../../../..')
const designIllustrationsDir = resolve(repoRoot, 'design/illustrations')
const webIllustrationsDir = resolve(repoRoot, 'frontend/src/assets/illustrations')

// The scope attribute Vue stamped on a mounted component's root element.
function scopeIdOf(component, props) {
  const wrapper = mount(component, { props })
  const id = wrapper.element.getAttributeNames().find((name) => name.startsWith('data-v-'))
  wrapper.unmount()
  if (!id) throw new Error('component is not scoped')
  return id
}

function compileSfcStyles(filename, scopeId) {
  const source = readFileSync(resolve(here, filename), 'utf8')
  const { descriptor } = parseSfc(source, { filename })
  return descriptor.styles
    .map((style) => {
      const compiled = compileStyle({
        source: style.content,
        filename,
        id: scopeId,
        scoped: Boolean(style.scoped),
      })
      if (compiled.errors.length > 0) {
        throw new Error(`Style compile errors in ${filename}: ${compiled.errors.join(', ')}`)
      }
      return compiled.code
    })
    .join('\n')
}

function withInjectedStyle(css, fn) {
  const styleEl = document.createElement('style')
  styleEl.textContent = css
  document.head.appendChild(styleEl)
  try {
    return fn()
  } finally {
    styleEl.remove()
  }
}

describe('Lingnan motif SVG assets', () => {
  it('keeps design/illustrations and frontend/src/assets/illustrations in sync and fill-clean', () => {
    expect(MOTIF_NAMES).toEqual([
      'rams',
      'qilou',
      'frangipani',
      'tower',
      'chenjiaci',
      'diaolou',
      'lion',
      'kapok',
      'skyline',
    ])

    for (const name of MOTIF_NAMES) {
      const sourceSvg = readFileSync(resolve(designIllustrationsDir, `${name}.svg`), 'utf8')
      const webSvg = readFileSync(resolve(webIllustrationsDir, `${name}.svg`), 'utf8')
      expect(webSvg).toBe(sourceSvg)
      expect(sourceSvg).toContain('fill="currentColor"')

      if (name === 'skyline') {
        expect(sourceSvg).toContain('viewBox="0 0 360 88"')
        expect(sourceSvg).toContain('fill="var(--kapok, #C8553D)"')
        expect(sourceSvg.replace('fill="var(--kapok, #C8553D)"', '')).not.toMatch(/fill="#/)
      } else {
        expect(sourceSvg).not.toMatch(/fill="#/)
      }
    }
  })

  it('documents every SVG in design/illustrations/README.md with concise paragraphs', () => {
    const readme = readFileSync(resolve(designIllustrationsDir, 'README.md'), 'utf8')
    for (const name of MOTIF_NAMES) {
      expect(readme).toContain(`${name}.svg`)
    }
    const paragraphs = readme
      .split(/\n\s*\n/)
      .map((block) => block.trim())
      .filter((block) => block && !block.startsWith('#') && !block.startsWith('-'))
    for (const paragraph of paragraphs) {
      expect(paragraph.length).toBeLessThan(400)
    }
  })
})

describe('AppMotif', () => {
  it.each(MOTIF_NAMES)('renders inline SVG for motif "%s" with aria-hidden', (name) => {
    const wrapper = mount(AppMotif, { props: { name } })
    const root = wrapper.find('.app-motif')
    expect(root.exists()).toBe(true)
    expect(root.attributes('aria-hidden')).toBe('true')
    expect(root.attributes('data-motif')).toBe(name)
    expect(wrapper.find('svg').exists()).toBe(true)
    expect(wrapper.find('img').exists()).toBe(false)
  })

  it('validates motif names strictly', () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    try {
      for (const name of MOTIF_NAMES) mount(AppMotif, { props: { name } })
      expect(warn).not.toHaveBeenCalled()
      for (const name of ['unknown-motif', '']) {
        warn.mockClear()
        mount(AppMotif, { props: { name } })
        expect(warn.mock.calls.some((c) => String(c[0]).includes('Invalid prop'))).toBe(true)
      }
    } finally {
      warn.mockRestore()
    }
  })
})

describe('AppEmpty', () => {
  const expectedMapping = [
    ['study', 'rams'],
    ['life', 'qilou'],
    ['community', 'frangipani'],
    ['messages', 'tower'],
    ['no-results', 'chenjiaci'],
    ['error', 'diaolou'],
    ['done', 'lion'],
  ]

  it.each(expectedMapping)(
    'renders arch spot and "%s" → "%s" motif when category is set',
    (category, expectedMotif) => {
      const wrapper = mount(AppEmpty, {
        props: {
          category,
          title: 'Empty title',
          description: 'Helpful hint',
        },
      })

      const spot = wrapper.find('.app-empty__spot')
      expect(spot.exists()).toBe(true)
      expect(spot.attributes('aria-hidden')).toBe('true')
      expect(spot.attributes('data-category')).toBe(category)

      const arch = wrapper.find('.app-empty__arch')
      expect(arch.exists()).toBe(true)
      expect(arch.attributes('viewBox')).toBe('0 0 200 170')
      expect(arch.find('path').attributes('d')).toBe('M20 170V80a80 70 0 01160 0v90z')

      const motif = wrapper.find('.app-empty__motif')
      expect(motif.exists()).toBe(true)
      expect(motif.attributes('data-motif')).toBe(expectedMotif)
      expect(motif.attributes('style')).toContain(`width: ${EMPTY_CATEGORY_MOTIFS[category].width}`)

      expect(wrapper.find('.app-empty__icon').exists()).toBe(false)
      expect(wrapper.text()).toContain('Empty title')
      expect(wrapper.text()).toContain('Helpful hint')
    },
  )

  it('keeps existing icon slot, props, and action emit working when category is omitted', async () => {
    const wrapper = mount(AppEmpty, {
      props: {
        title: 'Custom empty',
        description: 'Details here',
        actionText: 'Try again',
        actionVariant: 'primary',
        accent: 'var(--c-primary)',
      },
      slots: {
        icon: '<span class="legacy-icon">*</span>',
      },
    })

    expect(wrapper.find('.app-empty__spot').exists()).toBe(false)
    expect(wrapper.find('.app-empty__icon').exists()).toBe(true)
    expect(wrapper.find('.legacy-icon').exists()).toBe(true)
    expect(wrapper.text()).toContain('Custom empty')
    expect(wrapper.text()).toContain('Details here')

    const button = wrapper.find('button')
    expect(button.text()).toBe('Try again')
    await button.trigger('click')
    expect(wrapper.emitted('action')).toHaveLength(1)
  })

  it('falls back to common.noData when title is omitted', () => {
    const wrapper = mount(AppEmpty)
    expect(wrapper.find('.app-empty__title').text()).toBe('common.noData')
  })
})

describe('SeasonalAccent', () => {
  it.each([
    ['Feb 1 (Date)', new Date(2026, 1, 1)],
    ['Feb 1 (ISO date)', '2026-02-01'],
    ['Feb 28', new Date(2026, 1, 28)],
    ['Feb 29 leap year', '2024-02-29'],
    ['Mar 1', new Date(2026, 2, 1)],
    ['Mar 31 (Date)', new Date(2026, 2, 31, 23, 59, 59)],
    ['Mar 31 (ISO date)', '2026-03-31'],
  ])('renders the kapok sprig on %s', (_label, now) => {
    const wrapper = mount(SeasonalAccent, { props: { now } })
    const root = wrapper.find('.seasonal-accent')
    expect(root.exists()).toBe(true)
    expect(root.attributes('aria-hidden')).toBe('true')
    expect(wrapper.find('[data-motif="kapok"]').exists()).toBe(true)
  })

  it.each([
    ['Jan 31 (Date)', new Date(2026, 0, 31, 23, 59, 59)],
    ['Jan 31 (ISO date)', '2026-01-31'],
    ['Apr 1 (Date)', new Date(2026, 3, 1, 0, 0, 0)],
    ['Apr 1 (ISO date)', '2026-04-01'],
    ['Jul 15', '2026-07-15'],
    ['Dec 31', '2026-12-31'],
  ])('does not render outside 1 Feb – 31 Mar on %s', (_label, now) => {
    const wrapper = mount(SeasonalAccent, { props: { now } })
    expect(wrapper.find('.seasonal-accent').exists()).toBe(false)
    expect(wrapper.html()).toBe('<!--v-if-->')
  })

  it('scopes the dark-theme opacity rule to .seasonal-accent and never targets [data-theme="dark"] alone', () => {
    const scopeId = scopeIdOf(SeasonalAccent, { now: '2026-03-01' })
    const compiledCss = compileSfcStyles('SeasonalAccent.vue', scopeId)

    expect(compiledCss).not.toMatch(/(?:^|[},])\s*\[data-theme="dark"\]\s*\{/)
    expect(compiledCss).toMatch(
      new RegExp(`\\[data-theme="dark"\\]\\s+\\.seasonal-accent\\[${scopeId}\\]\\s*\\{[^}]*opacity\\s*:\\s*0\\.2`),
    )

    withInjectedStyle(compiledCss, () => {
      const host = document.createElement('div')
      document.body.appendChild(host)
      const wrapper = mount(SeasonalAccent, {
        props: { now: '2026-03-01' },
        attachTo: host,
      })
      try {
        const accentEl = wrapper.find('.seasonal-accent').element
        expect(getComputedStyle(accentEl).opacity).toBe('0.16')

        host.setAttribute('data-theme', 'dark')
        expect(getComputedStyle(host).opacity).not.toBe('0.2')
        expect(getComputedStyle(accentEl).opacity).toBe('0.2')
      } finally {
        wrapper.unmount()
        host.remove()
      }
    })
  })
})

describe('LoginSkyline', () => {
  it('renders the skyline motif as an aria-hidden background layer', () => {
    const wrapper = mount(LoginSkyline)
    const root = wrapper.find('.login-skyline')
    expect(root.exists()).toBe(true)
    expect(root.attributes('aria-hidden')).toBe('true')
    const motif = wrapper.find('[data-motif="skyline"]')
    expect(motif.exists()).toBe(true)
    expect(motif.attributes('aria-hidden')).toBe('true')
    expect(motif.find('svg').exists()).toBe(true)
  })

  it('applies light and dark skyline palettes directly to .login-skyline under data-theme="dark"', () => {
    const scopeId = scopeIdOf(LoginSkyline)
    const compiledCss = compileSfcStyles('LoginSkyline.vue', scopeId)

    expect(compiledCss).not.toMatch(/(?:^|[},])\s*\[data-theme="dark"\]\s*\{/)
    expect(compiledCss).toMatch(
      new RegExp(`\\[data-theme="dark"\\]\\s+\\.login-skyline\\[${scopeId}\\]\\s*\\{`),
    )

    withInjectedStyle(compiledCss, () => {
      const host = document.createElement('div')
      document.body.appendChild(host)
      const wrapper = mount(LoginSkyline, { attachTo: host })
      try {
        const skylineEl = wrapper.find('.login-skyline').element
        const lightStyle = getComputedStyle(skylineEl)
        expect(lightStyle.color).toBe('rgb(157, 184, 166)')
        expect(lightStyle.getPropertyValue('--kapok').trim().toUpperCase()).toBe('#E2A493')

        host.setAttribute('data-theme', 'dark')
        const darkStyle = getComputedStyle(skylineEl)
        expect(darkStyle.color).toBe('rgb(62, 90, 74)')
        expect(darkStyle.getPropertyValue('--kapok').trim().toUpperCase()).toBe('#7A4436')
      } finally {
        wrapper.unmount()
        host.remove()
      }
    })
  })
})

describe('Light theme paper texture', () => {
  it('applies subtle paper noise in light theme and disables it in dark and reduced-transparency/high-contrast modes', () => {
    const css = readFileSync(resolve(here, '../../style.css'), 'utf8')
    const [lightBlock, darkBlock] = css.split('[data-theme="dark"]')
    expect(lightBlock).toContain('--paper-noise: url("data:image/svg+xml,')
    expect(darkBlock).toContain('--paper-noise: none;')
    expect(css).toContain('prefers-reduced-transparency: reduce')
    expect(css).toContain('prefers-contrast: more')
    expect(css).toContain('forced-colors: active')
    expect(css).toMatch(/\.paper-canvas[\s\S]*background-image:\s*var\(--paper-noise\)/)
  })

  it('keeps paper texture visible on /topic/home root despite opaque --c-bg background', () => {
    const topicHome = readFileSync(resolve(here, '../../views/topic/Home.vue'), 'utf8')
    expect(topicHome).toContain('paper-canvas')
  })
})
