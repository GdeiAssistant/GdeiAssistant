import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const api = vi.hoisted(() => ({
  fetchSocialUser: vi.fn(), followUser: vi.fn(), unfollowUser: vi.fn(), blockUser: vi.fn(), unblockUser: vi.fn(), createConversation: vi.fn()
}))
vi.mock('@/api/moderationEndpoints.js', () => ({ postModerationReport: vi.fn() }))
vi.mock('../../api/social.js', () => api)
vi.mock('../../composables/useSocialRealtime.js', () => ({ useSocialRealtime: () => ({ onEvent: () => () => {}, ensureConnected: vi.fn() }) }))
vi.mock('../../components/social/AuthAvatar.vue', () => ({ default: { template: '<i />' } }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }), useRoute: () => ({ params: { id: '9' } }) }))
vi.mock('vue-i18n', async original => ({ ...(await original()), useI18n: () => ({ t: key => key }) }))

import UserHome from './UserHome.vue'

const flush = async () => { for (let i = 0; i < 6; i++) await Promise.resolve(); await nextTick() }
let app, root

async function mount() {
  root = document.createElement('div'); document.body.append(root)
  app = createApp(UserHome)
  app.component('RouterLink', { template: '<a><slot /></a>' })
  app.config.globalProperties.$t = key => key
  app.mount(root); await flush()
}
const clickRetry = () => [...root.querySelectorAll('button')].find(button => button.textContent.includes('common.retry')).click()
const user = { id: 9, nickname: 'Alice', relationship: 'SELF', followingCount: 0, followerCount: 0, friendCount: 0 }

describe('social user home load failure', () => {
  beforeEach(() => vi.clearAllMocks())
  afterEach(() => { app?.unmount(); root?.remove() })

  it('shows a failure panel instead of user-not-found, and retry recovers', async () => {
    api.fetchSocialUser.mockRejectedValueOnce(new Error('synthetic outage'))
    await mount()
    expect(root.textContent).toContain('common.loadFailed')
    expect(root.textContent).not.toContain('social.userNotFound')

    api.fetchSocialUser.mockResolvedValue({ data: user })
    clickRetry(); await flush()
    expect(api.fetchSocialUser).toHaveBeenCalledTimes(2)
    expect(api.fetchSocialUser).toHaveBeenLastCalledWith('9')
    expect(root.textContent).not.toContain('common.loadFailed')
    expect(root.textContent).toContain('Alice')
  })

  it('drops the shown profile when the user becomes unavailable after blocking', async () => {
    api.fetchSocialUser.mockResolvedValueOnce({ data: { ...user, relationship: 'NONE' } })
    await mount()
    expect(root.textContent).toContain('Alice')
    api.blockUser.mockResolvedValue({})
    api.fetchSocialUser.mockRejectedValueOnce(Object.assign(new Error('gone'), { status: 404, response: {} }))
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    ;[...root.querySelectorAll('button')].find(button => button.textContent.includes('social.block')).click()
    await flush()
    expect(api.blockUser).toHaveBeenCalled()
    expect(root.textContent).not.toContain('Alice')
    expect(root.textContent).toContain('social.userNotFound')
  })

  it('keeps user-not-found for a 404', async () => {
    api.fetchSocialUser.mockRejectedValueOnce(Object.assign(new Error('gone'), { status: 404, response: {} }))
    await mount()
    expect(root.textContent).toContain('social.userNotFound')
    expect(root.textContent).not.toContain('common.loadFailed')
  })
})
