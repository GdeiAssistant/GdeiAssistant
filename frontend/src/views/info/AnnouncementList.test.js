import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  messageUnread: null,
  refresh: vi.fn(),
  page: vi.fn(),
  readAll: vi.fn(),
}))

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))
vi.mock('@/composables/useMessageUnread', async () => {
  const { reactive } = await import('vue')
  mocks.messageUnread = reactive({ announcement: 0 })
  return { messageUnread: mocks.messageUnread, refreshMessageUnread: mocks.refresh }
})
vi.mock('../../api/informationEndpoints.js', () => ({
  getInformationAnnouncementPage: mocks.page,
  postInformationAnnouncementReadall: mocks.readAll,
}))

import AnnouncementList from './AnnouncementList.vue'

const readAllButton = (wrapper) => wrapper.findAll('button').find((button) => button.text() === 'info.markAllRead')

describe('info/AnnouncementList.vue', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.page.mockResolvedValue({ success: true, data: [{ id: '1', title: 'Notice', publishTime: '', content: '' }] })
  })

  it('offers to mark everything read only while something is unread', async () => {
    mocks.messageUnread.announcement = 2
    mocks.readAll.mockResolvedValue({ success: true })
    mocks.refresh.mockImplementation(async () => {
      if (mocks.readAll.mock.calls.length) mocks.messageUnread.announcement = 0
    })
    const wrapper = mount(AnnouncementList)
    await flushPromises()

    await readAllButton(wrapper).trigger('click')
    await flushPromises()

    expect(mocks.readAll).toHaveBeenCalledTimes(1)
    expect(readAllButton(wrapper)).toBeUndefined()
  })

  it('keeps the button when the request fails', async () => {
    mocks.messageUnread.announcement = 2
    mocks.refresh.mockResolvedValue()
    mocks.readAll.mockRejectedValue(new Error('offline'))
    const wrapper = mount(AnnouncementList)
    await flushPromises()

    await readAllButton(wrapper).trigger('click')
    await flushPromises()

    expect(readAllButton(wrapper).attributes('disabled')).toBeUndefined()
    expect(wrapper.text()).toContain('Notice')
  })
})
