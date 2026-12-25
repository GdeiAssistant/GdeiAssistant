import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'

const mocks = vi.hoisted(() => ({
  getBorrowedBooks: vi.fn(),
  renewBook: vi.fn(),
  getLostFoundProfile: vi.fn(),
  postLostFoundItemByIdDidfound: vi.fn(),
  getCurrentUserProfile: vi.fn(),
  getTopicKeywordPage050: vi.fn(),
  postTopicByIdLike: vi.fn(),
  getInformationAnnouncementById: vi.fn(),
  requestPost: vi.fn(),
  refreshMessageUnread: vi.fn(),
  getSchedule: vi.fn(),
  updateScheduleCache: vi.fn(),
  addCustomSchedule: vi.fn(),
  deleteCustomSchedule: vi.fn(),
  getUserdataState: vi.fn(),
  postUserdataExport: vi.fn(),
  postUserdataDownload: vi.fn(),
  toastSuccess: vi.fn(),
  toastError: vi.fn(),
  toastLoading: vi.fn(),
  toastHideLoading: vi.fn(),
  showErrorTopTips: vi.fn(),
  routerPush: vi.fn(),
  routerReplace: vi.fn(),
  routerBack: vi.fn(),
}))

const mockRoute = reactive({
  path: '/lostandfound/profile',
  fullPath: '/lostandfound/profile',
  query: {},
  params: { id: '42' },
})

vi.mock('@/api/collection', () => ({
  getBorrowedBooks: mocks.getBorrowedBooks,
  renewBook: mocks.renewBook,
}))
vi.mock('@/api/lostandfoundEndpoints.js', () => ({
  getLostFoundProfile: mocks.getLostFoundProfile,
  postLostFoundItemByIdDidfound: mocks.postLostFoundItemByIdDidfound,
}))
vi.mock('@/api/user.js', () => ({
  getCurrentUserProfile: mocks.getCurrentUserProfile,
}))
vi.mock('@/api/topicEndpoints.js', () => ({
  getTopicKeywordPage050: mocks.getTopicKeywordPage050,
  postTopicByIdLike: mocks.postTopicByIdLike,
}))
vi.mock('@/api/informationEndpoints.js', () => ({
  getInformationAnnouncementById: mocks.getInformationAnnouncementById,
}))
vi.mock('@/utils/request', () => ({
  default: { post: mocks.requestPost },
}))
vi.mock('@/composables/useMessageUnread', () => ({
  refreshMessageUnread: mocks.refreshMessageUnread,
}))
vi.mock('@/api/schedule', () => ({
  getSchedule: mocks.getSchedule,
  updateScheduleCache: mocks.updateScheduleCache,
  addCustomSchedule: mocks.addCustomSchedule,
  deleteCustomSchedule: mocks.deleteCustomSchedule,
}))
vi.mock('@/api/userdataEndpoints.js', () => ({
  getUserdataState: mocks.getUserdataState,
  postUserdataExport: mocks.postUserdataExport,
  postUserdataDownload: mocks.postUserdataDownload,
}))
vi.mock('@/composables/useToast', () => ({
  useToast: () => ({
    success: mocks.toastSuccess,
    error: mocks.toastError,
    loading: mocks.toastLoading,
    hideLoading: mocks.toastHideLoading,
  }),
}))
vi.mock('@/utils/toast.js', () => ({
  showErrorTopTips: mocks.showErrorTopTips,
}))
vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: mocks.routerPush,
    replace: mocks.routerReplace,
    back: mocks.routerBack,
  }),
  useRoute: () => mockRoute,
}))
vi.mock('vue-i18n', () => ({
  useI18n: () => ({
    t: (key) => key,
  }),
}))

import BookView from './book/Book.vue'
import AnnouncementDetailView from './info/AnnouncementDetail.vue'
import LostAndFoundProfileView from './lostandfound/Profile.vue'
import ScheduleView from './schedule/Schedule.vue'
import TopicSearchView from './topic/Search.vue'
import DownloadView from './user/Download.vue'

beforeEach(() => {
  Object.values(mocks).forEach((fn) => fn.mockReset())
  mockRoute.query = {}
  mockRoute.params = { id: '42' }
  mockRoute.fullPath = '/lostandfound/profile'
})

describe('Book.vue empty vs error state', () => {
  it('shows error category when loading borrowed books fails and life category when empty', async () => {
    mocks.getBorrowedBooks.mockRejectedValueOnce(new Error('network down'))
    const wrapper = mount(BookView)

    await wrapper.find('input[type="password"]').setValue('secret')
    await wrapper.find('button.ui-btn-primary').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-category="error"]').exists()).toBe(true)
    expect(wrapper.find('[data-category="life"]').exists()).toBe(false)

    mocks.getBorrowedBooks.mockResolvedValueOnce({ success: true, data: [] })
    await wrapper.find('.app-empty__action').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-category="error"]').exists()).toBe(false)
    expect(wrapper.find('[data-category="life"]').exists()).toBe(true)
  })
})

describe('lostandfound/Profile.vue error state across all tabs', () => {
  it('shows error category on lost, found, and didfound tabs when load fails', async () => {
    mocks.getCurrentUserProfile.mockResolvedValue({ data: { nickname: 'Tester' } })
    mocks.getLostFoundProfile.mockRejectedValue(new Error('failed'))
    mockRoute.query = { tab: 'didfound' }
    mockRoute.fullPath = '/lostandfound/profile?tab=didfound'

    const wrapper = mount(LostAndFoundProfileView, {
      global: { stubs: { CommunityHeader: true } },
    })
    await flushPromises()

    const errorSpots = wrapper.findAll('[data-category="error"]')
    expect(errorSpots).toHaveLength(3)
    expect(wrapper.find('[data-category="life"]').exists()).toBe(false)
  })
})

describe('topic/Search.vue pre-submit, empty, and error states', () => {
  it('does not show no-results before submitting, shows error on failure, and no-results on empty response', async () => {
    const wrapper = mount(TopicSearchView, {
      global: { stubs: { CommunityHeader: true } },
    })

    await wrapper.find('input[type="search"]').setValue('kapok')
    expect(wrapper.find('[data-category="no-results"]').exists()).toBe(false)
    expect(wrapper.find('[data-category="error"]').exists()).toBe(false)

    mocks.getTopicKeywordPage050.mockRejectedValueOnce(new Error('timeout'))
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[data-category="error"]').exists()).toBe(true)
    expect(wrapper.find('[data-category="no-results"]').exists()).toBe(false)

    mocks.getTopicKeywordPage050.mockResolvedValueOnce({ success: true, data: [] })
    await wrapper.find('.app-empty__action').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-category="error"]').exists()).toBe(false)
    expect(wrapper.find('[data-category="no-results"]').exists()).toBe(true)

    await wrapper.find('input[type="search"]').setValue('  ')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(wrapper.find('[data-category="no-results"]').exists()).toBe(false)
    expect(wrapper.find('[data-category="error"]').exists()).toBe(false)
  })
})

describe('info/AnnouncementDetail.vue error vs not-found states', () => {
  it('shows only error category when loading fails', async () => {
    mocks.getInformationAnnouncementById.mockRejectedValueOnce(new Error('500'))
    const wrapper = mount(AnnouncementDetailView)
    await flushPromises()

    expect(wrapper.find('[data-category="error"]').exists()).toBe(true)
    expect(wrapper.find('[data-category="no-results"]').exists()).toBe(false)
  })

  it('shows only no-results category when load succeeds with no item', async () => {
    mocks.getInformationAnnouncementById.mockResolvedValueOnce({ success: true, data: null })
    const wrapper = mount(AnnouncementDetailView)
    await flushPromises()

    expect(wrapper.find('[data-category="error"]').exists()).toBe(false)
    expect(wrapper.find('[data-category="no-results"]').exists()).toBe(true)
  })

  it('keeps the announcement visible when marking it read fails', async () => {
    mocks.getInformationAnnouncementById.mockResolvedValueOnce({
      success: true,
      data: { title: 'Kapok season notice', content: 'body' },
    })
    mocks.requestPost.mockRejectedValueOnce(new Error('read receipt failed'))
    const wrapper = mount(AnnouncementDetailView)
    await flushPromises()

    expect(wrapper.text()).toContain('Kapok season notice')
    expect(wrapper.find('[data-category="error"]').exists()).toBe(false)
  })
})

describe('schedule/Schedule.vue mobile empty states', () => {
  it('shows study empty state in mobile view for an empty week and per-day text for a single empty day', async () => {
    mocks.getSchedule.mockResolvedValueOnce({
      success: true,
      data: { week: 19, scheduleList: [] },
    })
    const emptyWeek = mount(ScheduleView)
    await flushPromises()

    const mobileEmptyWeek = emptyWeek.find('.schedule-mobile')
    expect(mobileEmptyWeek.find('[data-category="study"]').exists()).toBe(true)
    expect(mobileEmptyWeek.find('.schedule-mobile-empty').exists()).toBe(false)
    emptyWeek.unmount()

    mocks.getSchedule.mockResolvedValueOnce({
      success: true,
      data: {
        week: 2,
        scheduleList: [
          {
            scheduleName: 'Linear Algebra',
            scheduleLocation: 'A101',
            position: 0,
            row: 0,
            column: 0,
            scheduleLength: 2,
            minScheduleWeek: 1,
            maxScheduleWeek: 16,
          },
        ],
      },
    })
    const partialWeek = mount(ScheduleView)
    await flushPromises()

    // Select Tuesday (index 1) which has no classes while Monday (index 0) does
    const dayButtons = partialWeek.findAll('.schedule-strip__day')
    await dayButtons[1].trigger('click')
    await flushPromises()

    const mobilePartial = partialWeek.find('.schedule-mobile')
    expect(mobilePartial.find('[data-category="study"]').exists()).toBe(false)
    expect(mobilePartial.find('.schedule-mobile-empty').exists()).toBe(true)
    partialWeek.unmount()
  })
})

describe('user/Download.vue exported state motif', () => {
  it('renders AppEmpty category="done" (lion motif) when export is ready', async () => {
    mocks.getUserdataState.mockResolvedValueOnce({ success: true, data: 2 })
    const wrapper = mount(DownloadView)
    await flushPromises()

    expect(wrapper.find('[data-category="done"]').exists()).toBe(true)
    expect(wrapper.find('[data-motif="lion"]').exists()).toBe(true)
    expect(wrapper.html()).not.toContain('M20 6L9 17L4 12')
  })
})
