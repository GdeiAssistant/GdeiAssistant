import { execFileSync } from 'node:child_process'
import { readFileSync, readdirSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import AppEmpty from './AppEmpty.vue'
import SeasonalAccent from './SeasonalAccent.vue'
import { sceneryUrl } from '@/components/scenery/scenery.js'
import { EMPTY_CATEGORY_MOTIFS } from './motifs.js'

vi.mock('vue-i18n', () => ({
  useI18n: () => ({
    t: (key) => key,
  }),
}))

const here = dirname(fileURLToPath(import.meta.url))
const repoRoot = resolve(here, '../../../..')
const designIllustrationsDir = resolve(repoRoot, 'design/illustrations')
const DRAWINGS = readdirSync(designIllustrationsDir)
  .filter((file) => file.endsWith('.svg'))
  .map((file) => file.replace('.svg', ''))

describe('Lingnan drawings', () => {
  it('keeps the line drawings single-colour so every client can tint them', () => {
    expect(DRAWINGS.length).toBeGreaterThan(0)
    for (const name of DRAWINGS) {
      const svg = readFileSync(resolve(designIllustrationsDir, `${name}.svg`), 'utf8')
      expect(svg).toContain('fill="currentColor"')
      expect(svg.replace('fill="var(--kapok, #C8553D)"', '')).not.toMatch(/fill="#/)
    }
  })

  it('has coloured scenery that matches the generator output', () => {
    expect(() => execFileSync(process.execPath, [
      resolve(repoRoot, 'design/generate-illustrations.mjs'), '--check'
    ], { stdio: 'pipe' })).not.toThrow()
  })

  it('has a day and a night picture for every empty state', () => {
    for (const { motif } of Object.values(EMPTY_CATEGORY_MOTIFS)) {
      expect(sceneryUrl(`${motif}-day`)).toBeTruthy()
      expect(sceneryUrl(`${motif}-night`)).toBeTruthy()
    }
    expect(() => sceneryUrl('unknown')).toThrow('Unknown scenery')
  })

  it('documents every SVG in design/illustrations/README.md with concise paragraphs', () => {
    const readme = readFileSync(resolve(designIllustrationsDir, 'README.md'), 'utf8')
    for (const name of DRAWINGS) expect(readme).toContain(`${name}.svg`)
    const paragraphs = readme
      .split(/\n\s*\n/)
      .map((block) => block.trim())
      .filter((block) => block && !block.startsWith('#') && !block.startsWith('-'))
    for (const paragraph of paragraphs) expect(paragraph.length).toBeLessThan(400)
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
    'renders "%s" → "%s" motif when category is set',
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

      const motif = wrapper.find('.app-empty__motif')
      expect(motif.exists()).toBe(true)
      expect(motif.attributes('data-motif')).toBe(expectedMotif)
      expect(motif.attributes('style')).toContain(`height: ${EMPTY_CATEGORY_MOTIFS[category].height}`)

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
})
