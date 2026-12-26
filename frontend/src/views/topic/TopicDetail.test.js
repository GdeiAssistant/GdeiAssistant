import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const api = vi.hoisted(() => ({ getTopicById: vi.fn(), postTopicByIdLike: vi.fn() }))
vi.mock('@/api/moderationEndpoints.js', () => ({ postModerationReport: vi.fn() }))
vi.mock('../../api/topicEndpoints.js', () => api)
vi.mock('vue-router', () => ({ useRouter: () => ({ back: vi.fn(), push: vi.fn() }), useRoute: () => ({ params: { id: '7' } }) }))
vi.mock('vue-i18n', async original => ({ ...(await original()), useI18n: () => ({ t: key => key }) }))

import TopicDetail from './Detail.vue'

const flush = async () => { for (let i = 0; i < 6; i++) await Promise.resolve(); await nextTick() }
let app, root

async function mount() {
  root = document.createElement('div'); document.body.append(root)
  app = createApp(TopicDetail)
  app.mount(root); await flush()
}
const clickRetry = () => [...root.querySelectorAll('button')].find(button => button.textContent.includes('common.retry')).click()

describe('topic detail load failure', () => {
  beforeEach(() => vi.clearAllMocks())
  afterEach(() => { app?.unmount(); root?.remove() })

  it('shows a failure panel instead of not-found, and retry recovers', async () => {
    api.getTopicById.mockRejectedValueOnce(new Error('synthetic outage'))
    await mount()
    expect(root.textContent).toContain('common.loadFailed')
    expect(root.textContent).not.toContain('topic.detail.notFound')

    api.getTopicById.mockResolvedValue({ success: true, data: { id: 7, topic: 'x', content: 'hello', likeCount: 1 } })
    clickRetry(); await flush()
    expect(api.getTopicById).toHaveBeenCalledTimes(2)
    expect(api.getTopicById).toHaveBeenLastCalledWith('7')
    expect(root.textContent).not.toContain('common.loadFailed')
    expect(root.textContent).toContain('hello')
  })

  it.each([
    ['HTTP 404', { status: 404, response: {} }],
    ['HTTP 200 with the not-exist code', { status: 200, businessCode: 40401, response: {} }]
  ])('keeps not-found for %s', async (_, fields) => {
    api.getTopicById.mockRejectedValueOnce(Object.assign(new Error('gone'), fields))
    await mount()
    expect(root.textContent).toContain('topic.detail.notFound')
    expect(root.textContent).not.toContain('common.loadFailed')
  })

  it('keeps not-found for a response without data', async () => {
    api.getTopicById.mockResolvedValueOnce({ success: true, data: null })
    await mount()
    expect(root.textContent).toContain('topic.detail.notFound')
    expect(root.textContent).not.toContain('common.loadFailed')
  })
})
