import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const api = vi.hoisted(() => ({ getDatingProfileById: vi.fn(), postDatingPick: vi.fn() }))
const router = vi.hoisted(() => ({ back: vi.fn(), push: vi.fn() }))
vi.mock('@/api/moderationEndpoints.js', () => ({ postModerationReport: vi.fn() }))
vi.mock('../../api/datingEndpoints.js', () => api)
vi.mock('vue-router', () => ({ useRouter: () => router, useRoute: () => ({ params: { id: '7' } }) }))
vi.mock('vue-i18n', async original => ({ ...(await original()), useI18n: () => ({ t: key => key, locale: { value: 'zh-CN' } }) }))

import DatingDetail from './Detail.vue'

const flush = async () => { for (let i = 0; i < 6; i++) await Promise.resolve(); await nextTick() }
let app, root

async function mount() {
  root = document.createElement('div'); document.body.append(root)
  app = createApp(DatingDetail)
  app.mount(root); await flush()
}

const buttonByText = text => [...root.querySelectorAll('button')].find(button => button.textContent.includes(text))
const successPayload = {
  success: true,
  data: {
    profile: { profileId: 7, nickname: 'Alice', content: 'hello dating', grade: 2, faculty: 'CS', hometown: 'GZ' },
    pictureURL: '/img/dating/1.png',
    isContactVisible: true
  }
}

describe('dating detail load states', () => {
  beforeEach(() => vi.clearAllMocks())
  afterEach(() => { app?.unmount(); root?.remove() })

  it('shows the retry panel for a temporary failure and recovers', async () => {
    api.getDatingProfileById.mockRejectedValueOnce(new Error('synthetic outage'))
    await mount()
    expect(root.textContent).toContain('common.loadFailed')
    expect(root.textContent).not.toContain('dating.detail.notFound')

    api.getDatingProfileById.mockResolvedValueOnce(successPayload)
    buttonByText('common.retry').click(); await flush()
    expect(api.getDatingProfileById).toHaveBeenCalledTimes(2)
    expect(root.textContent).not.toContain('common.loadFailed')
    expect(root.textContent).toContain('Alice')
  })

  it('shows the empty state with a back action for a permanent failure', async () => {
    api.getDatingProfileById.mockRejectedValueOnce(Object.assign(new Error('gone'), {
      status: 200,
      businessCode: 40401,
      response: {}
    }))
    await mount()
    expect(root.textContent).toContain('dating.detail.notFound')
    expect(root.textContent).not.toContain('common.loadFailed')
    expect(buttonByText('common.retry')).toBeUndefined()

    buttonByText('common.back').click(); await flush()
    expect(router.push).toHaveBeenCalledWith('/dating/home')
  })

  it('renders the profile and pick action on success', async () => {
    api.getDatingProfileById.mockResolvedValueOnce(successPayload)
    await mount()
    expect(root.textContent).toContain('Alice')
    expect(root.textContent).toContain('hello dating')
    expect(root.textContent).toContain('dating.detail.submitAction')
    expect(root.textContent).not.toContain('dating.detail.notFound')
  })
})
