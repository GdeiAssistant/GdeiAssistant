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
  it('renders SeasonalAccent inside .home-today during 1 Feb – 31 Mar without overriding its date prop', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date(2026, 2, 15, 10, 0, 0))

    const wrapper = mountHome()
    await flushPromises()

    const accentComponent = wrapper.findComponent(SeasonalAccent)
    expect(accentComponent.exists()).toBe(true)
    expect(accentComponent.props('now')).toBeNull()

    const todayCard = wrapper.find('.home-today')
    expect(todayCard.exists()).toBe(true)

    const accentInCard = todayCard.findAll('.seasonal-accent')
    expect(accentInCard).toHaveLength(1)
    expect(wrapper.findAll('.seasonal-accent')).toHaveLength(1)
    expect(accentInCard[0].attributes('aria-hidden')).toBe('true')
    expect(todayCard.find('[data-motif="kapok"]').exists()).toBe(true)

    expect(todayCard.find('#home-today-title').exists()).toBe(true)
    expect(todayCard.find('.home-week-link').exists()).toBe(true)
    expect(todayCard.find('.home-ruler').exists()).toBe(true)

    wrapper.unmount()
  })

  it('hides SeasonalAccent inside .home-today outside 1 Feb – 31 Mar', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date(2026, 9, 12, 10, 0, 0))

    const wrapper = mountHome()
    await flushPromises()

    expect(wrapper.find('.home-today').exists()).toBe(true)
    expect(wrapper.findAll('.seasonal-accent')).toHaveLength(0)

    wrapper.unmount()
  })
})

describe('Login.vue Lingnan skyline', () => {
  it('renders LoginSkyline once inside .login-visual with aria-hidden and unique wave symbol id', () => {
    const wrapper = mountLogin()

    const skylines = wrapper.findAll('.login-skyline')
    expect(skylines).toHaveLength(1)
    expect(skylines[0].attributes('aria-hidden')).toBe('true')

    const motifs = wrapper.findAll('[data-motif="skyline"]')
    expect(motifs).toHaveLength(1)
    expect(motifs[0].attributes('aria-hidden')).toBe('true')

    // The SVG uses a fixed id="skyline-wave" for <use>; ensure only one exists on the page.
    expect(wrapper.findAll('#skyline-wave')).toHaveLength(1)

    const visual = wrapper.find('.login-visual')
    expect(visual.exists()).toBe(true)
    expect(visual.attributes('aria-hidden')).toBe('true')
    expect(visual.find('.login-skyline').exists()).toBe(true)
    expect(visual.find('.login-visual__grid').exists()).toBe(false)

    // Existing language selector and form controls remain intact.
    expect(wrapper.find('.login-locale select').exists()).toBe(true)
    expect(wrapper.find('input[autocomplete="username"]').exists()).toBe(true)
    expect(wrapper.find('input[autocomplete="current-password"]').exists()).toBe(true)

    wrapper.unmount()
  })
})
