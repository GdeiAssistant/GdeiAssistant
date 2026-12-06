import { flushPromises, mount } from '@vue/test-utils'
import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '@/i18n'
import NewsList from './NewsList.vue'

const mocks = vi.hoisted(() => ({
  getInformationNewsTypePage: vi.fn(),
  push: vi.fn(),
  back: vi.fn(),
}))

vi.mock('../../api/informationEndpoints.js', () => ({
  getInformationNewsTypePage: mocks.getInformationNewsTypePage,
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: mocks.push,
    back: mocks.back,
  }),
}))

describe('NewsList', () => {
  beforeEach(() => {
    i18n.global.locale.value = 'zh-CN'
    mocks.getInformationNewsTypePage.mockReset()
    mocks.push.mockReset()
    mocks.back.mockReset()
    mocks.getInformationNewsTypePage.mockResolvedValue({
      success: true,
      data: [
        { id: 'n1', title: '校园新闻测试条目', publishDate: '2026-04-01' },
      ],
    })
  })

  it('renders a single tablist with four line-icon tabs and switches categories on click', async () => {
    const wrapper = mount(NewsList, {
      global: { plugins: [i18n] },
    })
    await flushPromises()

    expect(wrapper.find('.news-page').classes()).toContain('w-full')
    expect(wrapper.find('.news-page').classes()).not.toContain('w-screen')

    const tablist = wrapper.find('nav.news-tabs[role="tablist"]')
    expect(tablist.exists()).toBe(true)

    const tabs = tablist.findAll('button[role="tab"]')
    expect(tabs).toHaveLength(4)
    expect(tabs[0].attributes('aria-selected')).toBe('true')
    expect(tabs[1].attributes('aria-selected')).toBe('false')
    expect(tablist.findAll('img')).toHaveLength(0)
    expect(tablist.findAll('svg')).toHaveLength(4)

    await tabs[2].trigger('click')
    await flushPromises()

    expect(tabs[2].attributes('aria-selected')).toBe('true')
    expect(mocks.getInformationNewsTypePage).toHaveBeenCalledWith(1, 0, 15)
    expect(mocks.getInformationNewsTypePage).toHaveBeenCalledWith(3, 0, 15)
  })

  it('keeps mobile bottom-bar ordering below 1024px and moves tabs under the page header at 1024px+', () => {
    const source = readFileSync(join(dirname(fileURLToPath(import.meta.url)), 'NewsList.vue'), 'utf8')
    const desktopQuery = '@media (min-width: 1024px)'
    const desktopStart = source.indexOf(desktopQuery)

    expect(desktopStart).toBeGreaterThan(-1)

    const mobileBlock = source.slice(0, desktopStart)
    const desktopBlock = source.slice(desktopStart)

    expect(mobileBlock).toMatch(/\.news-tabs\s*\{[^}]*order:\s*3;/s)
    expect(mobileBlock).toMatch(/\.news-page__scroll\s*\{[^}]*order:\s*2;/s)
    expect(desktopBlock).toMatch(/\.news-tabs\s*\{[^}]*order:\s*2;/s)
    expect(desktopBlock).toMatch(/\.news-page__scroll\s*\{[^}]*order:\s*3;/s)
  })
})
