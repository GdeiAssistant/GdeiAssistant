import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ref } from 'vue'

const mocks = vi.hoisted(() => ({
  getSchedule: vi.fn(),
  getSectionTimes: vi.fn(),
  requestGet: vi.fn(),
  refreshMessageUnread: vi.fn(),
  login: vi.fn(),
  routerPush: vi.fn(),
  toastError: vi.fn(),
  toastLoading: vi.fn(),
  toastHideLoading: vi.fn(),
  setLocale: vi.fn(),
  resetSocialRealtimeOnAuthChange: vi.fn(),
  messageUnread: {
    interaction: 0,
    service: 0,
    announcement: 0,
    errors: {},
  },
}))

vi.mock('vue-router', () => ({
  RouterLink: RouterLinkStub,
  useRoute: () => ({ query: {} }),
  useRouter: () => ({ push: mocks.routerPush }),
}))

vi.mock('vue-i18n', () => ({
  useI18n: () => ({
    t: (key) => key,
    locale: ref('zh-CN'),
  }),
}))

vi.mock('@/api/schedule', () => ({
  getSchedule: mocks.getSchedule,
  getSectionTimes: mocks.getSectionTimes,
}))

vi.mock('@/utils/request', () => ({
  default: { get: mocks.requestGet },
}))

vi.mock('@/composables/useMessageUnread', () => ({
  messageUnread: mocks.messageUnread,
  refreshMessageUnread: mocks.refreshMessageUnread,
}))

vi.mock('@/api/user.js', () => ({
  login: mocks.login,
}))

vi.mock('@/composables/useToast', () => ({
  useToast: () => ({
    error: mocks.toastError,
    loading: mocks.toastLoading,
    hideLoading: mocks.toastHideLoading,
  }),
}))

vi.mock('@/composables/useSocialRealtime.js', () => ({
  resetSocialRealtimeOnAuthChange: mocks.resetSocialRealtimeOnAuthChange,
}))

vi.mock('@/i18n', () => ({
  setLocale: mocks.setLocale,
}))

import SeasonalAccent from '@/components/ui/SeasonalAccent.vue'
import HomeView from './Home.vue'
import LoginView from './Login.vue'

function mountHome() {
  return mount(HomeView, {
    global: {
      mocks: {
        $t: (key) => key,
      },
      stubs: {
        RouterLink: RouterLinkStub,
      },
    },
  })
}

function mountLogin() {
  return mount(LoginView, {
    global: {
      stubs: {
        RouterLink: RouterLinkStub,
        'router-link': RouterLinkStub,
      },
    },
  })
}

beforeEach(() => {
  for (const value of Object.values(mocks)) {
    if (typeof value === 'function') value.mockReset()
  }
  mocks.getSchedule.mockResolvedValue({
    success: true,
    data: { week: 8, scheduleList: [] },
  })
  mocks.getSectionTimes.mockResolvedValue({
    success: true,
    data: null,
  })
  mocks.requestGet.mockResolvedValue({ success: true, data: [] })
  mocks.refreshMessageUnread.mockResolvedValue()
})

afterEach(() => {
  vi.useRealTimers()
})

describe('Home.vue seasonal kapok accent', () => {
  it('renders SeasonalAccent once in the home scenery during 1 Feb – 31 Mar without overriding its date prop', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date(2026, 2, 15, 10, 0, 0))

    const wrapper = mountHome()
    await flushPromises()

    const accentComponent = wrapper.findComponent(SeasonalAccent)
    expect(accentComponent.exists()).toBe(true)
    expect(accentComponent.props('now')).toBeNull()

    const accents = wrapper.findAll('.seasonal-accent')
    expect(accents).toHaveLength(1)
    expect(accents[0].attributes('aria-hidden')).toBe('true')
    expect(wrapper.find('.home-hero__sky .seasonal-accent').exists()).toBe(true)

    expect(wrapper.find('#home-today-title').exists()).toBe(true)
    expect(wrapper.find('.home-week-link').exists()).toBe(true)
    expect(wrapper.find('.home-ruler').exists()).toBe(true)

    wrapper.unmount()
  })

  it('hides SeasonalAccent outside 1 Feb – 31 Mar', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date(2026, 9, 12, 10, 0, 0))

    const wrapper = mountHome()
    await flushPromises()

    expect(wrapper.find('.home-today').exists()).toBe(true)
    expect(wrapper.findAll('.seasonal-accent')).toHaveLength(0)

    wrapper.unmount()
  })
})

describe('Login.vue Lingnan scenery', () => {
  it('draws the dusk scenery once and hides it from assistive technology', () => {
    const wrapper = mountLogin()

    const scenes = wrapper.findAll('.login-visual .lingnan-scene')
    expect(scenes).toHaveLength(1)
    expect(scenes[0].attributes('aria-hidden')).toBe('true')
    expect(scenes[0].attributes('data-time')).toBe('dusk')

    // Existing language selector and form controls remain intact.
    expect(wrapper.find('.login-locale select').exists()).toBe(true)
    expect(wrapper.find('input[autocomplete="username"]').exists()).toBe(true)
    expect(wrapper.find('input[autocomplete="current-password"]').exists()).toBe(true)

    wrapper.unmount()
  })
})
