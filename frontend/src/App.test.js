import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import i18n from '@/i18n'
import router from '@/router'
import App from './App.vue'

const mocks = vi.hoisted(() => ({
  getCurrentUserProfile: vi.fn(),
  refreshMessageUnread: vi.fn(),
  resetMessageUnread: vi.fn(),
}))

vi.mock('@/api/user', () => ({
  getCurrentUserProfile: mocks.getCurrentUserProfile,
}))

vi.mock('@/composables/useMessageUnread', async () => {
  const { ref } = await import('vue')
  return {
    messageBadge: ref('3'),
    refreshMessageUnread: mocks.refreshMessageUnread,
    resetMessageUnread: mocks.resetMessageUnread,
  }
})

function installMatchMedia(initialMatches) {
  let matches = initialMatches
  const listeners = new Set()
  const mediaQueryList = {
    media: '(min-width: 1024px)',
    get matches() {
      return matches
    },
    addEventListener: vi.fn((event, handler) => {
      if (event === 'change') listeners.add(handler)
    }),
    removeEventListener: vi.fn((event, handler) => {
      if (event === 'change') listeners.delete(handler)
    }),
  }

  Object.defineProperty(window, 'matchMedia', {
    configurable: true,
    writable: true,
    value: vi.fn((query) => {
      mediaQueryList.media = query
      return mediaQueryList
    }),
  })

  return {
    mediaQueryList,
    setMatches(nextMatches) {
      matches = nextMatches
      for (const listener of listeners) {
        listener({ matches: nextMatches, media: mediaQueryList.media })
      }
    },
  }
}

describe('App desktop shell sidebar mounting', () => {
  const originalMatchMedia = window.matchMedia
  let activeWrapper = null

  beforeEach(() => {
    localStorage.setItem('token', 'test-token')
    localStorage.removeItem('user_features_config')
    i18n.global.locale.value = 'zh-CN'
    window.scrollTo = vi.fn()
    mocks.getCurrentUserProfile.mockReset()
    mocks.refreshMessageUnread.mockReset()
    mocks.resetMessageUnread.mockReset()
    mocks.getCurrentUserProfile.mockResolvedValue({
      success: true,
      data: { username: 'gdeiassistant', nickname: '广二师同学' },
    })
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = null
    Object.defineProperty(window, 'matchMedia', {
      configurable: true,
      writable: true,
      value: originalMatchMedia,
    })
  })

  async function mountAt(path) {
    await router.push(path)
    await router.isReady()
    activeWrapper = mount(App, {
      global: {
        plugins: [router, i18n],
        stubs: {
          RouterView: { template: '<div data-testid="route-stub" />' },
        },
      },
    })
    await vi.dynamicImportSettled()
    await flushPromises()
    return activeWrapper
  }

  it('does not render AppSidebar or call profile/unread APIs at phone width', async () => {
    installMatchMedia(false)

    const wrapper = await mountAt('/appearance')

    expect(window.matchMedia).toHaveBeenCalledWith('(min-width: 1024px)')
    expect(wrapper.find('.campus-sidebar').exists()).toBe(false)
    expect(mocks.getCurrentUserProfile).not.toHaveBeenCalled()
    expect(mocks.refreshMessageUnread).not.toHaveBeenCalled()
  })

  it('mounts AppSidebar and refreshes unread count on standalone feature pages at desktop width', async () => {
    const media = installMatchMedia(true)

    const wrapper = await mountAt('/grade')

    expect(wrapper.find('.campus-sidebar').exists()).toBe(true)
    expect(wrapper.find('.campus-sidebar__badge').text()).toBe('3')
    expect(mocks.getCurrentUserProfile).toHaveBeenCalledTimes(1)
    expect(mocks.getCurrentUserProfile).toHaveBeenCalledWith({ skipErrorTip: true })
    expect(mocks.refreshMessageUnread).toHaveBeenCalledTimes(1)

    media.setMatches(false)
    await flushPromises()
    expect(wrapper.find('.campus-sidebar').exists()).toBe(false)
  })

  it('mounts AppSidebar when viewport grows to desktop width and skips AppLayout routes', async () => {
    const media = installMatchMedia(false)

    const wrapper = await mountAt('/grade')
    expect(wrapper.find('.campus-sidebar').exists()).toBe(false)
    expect(mocks.getCurrentUserProfile).not.toHaveBeenCalled()
    expect(mocks.refreshMessageUnread).not.toHaveBeenCalled()

    media.setMatches(true)
    await vi.dynamicImportSettled()
    await flushPromises()
    expect(wrapper.find('.campus-sidebar').exists()).toBe(true)
    expect(mocks.getCurrentUserProfile).toHaveBeenCalledTimes(1)
    expect(mocks.refreshMessageUnread).toHaveBeenCalledTimes(1)

    mocks.refreshMessageUnread.mockClear()
    await router.push('/home')
    await flushPromises()
    expect(wrapper.find('.campus-sidebar').exists()).toBe(false)
    expect(mocks.refreshMessageUnread).not.toHaveBeenCalled()
  })

  it('highlights the active feature entry and updates immediately when feature visibility changes', async () => {
    installMatchMedia(true)

    const wrapper = await mountAt('/grade')
    const activeItems = wrapper.findAll('.campus-sidebar__item--active')
    expect(activeItems).toHaveLength(1)
    expect(activeItems[0].text()).toContain('成绩')

    localStorage.setItem('user_features_config', JSON.stringify({ grade: false }))
    window.dispatchEvent(new Event('user-features-changed'))
    await flushPromises()

    const labels = wrapper.findAll('.campus-sidebar__nav .campus-sidebar__label').map((node) => node.text())
    expect(labels).not.toContain('成绩')
    expect(labels).toContain('课表')
  })
})
