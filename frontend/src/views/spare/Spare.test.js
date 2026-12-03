import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const api = vi.hoisted(() => ({ querySpareRoom: vi.fn() }))
vi.mock('../../api/spare.js', () => api)
vi.mock('vue-router', () => ({ useRouter: () => ({ back: vi.fn(), push: vi.fn() }) }))
vi.mock('vue-i18n', async original => ({ ...(await original()), useI18n: () => ({ t: key => key }) }))

import Spare from './Spare.vue'

const flush = async () => { for (let i = 0; i < 6; i++) await Promise.resolve(); await nextTick() }
let app, root

async function mount() {
  root = document.createElement('div'); document.body.append(root)
  app = createApp(Spare)
  app.mount(root); await flush()
}
const clickButton = (text) => [...root.querySelectorAll('button')].find(button => button.textContent.includes(text)).click()
const clickSearch = () => clickButton('spare.search')
const clickRetry = () => clickButton('common.retry')

describe('spare room load failure', () => {
  beforeEach(() => vi.clearAllMocks())
  afterEach(() => { app?.unmount(); root?.remove() })

  it('shows a failure panel instead of the empty state, and retry recovers', async () => {
    api.querySpareRoom.mockRejectedValueOnce(Object.assign(new Error('synthetic outage'), { status: 200, businessCode: 50301, response: {} }))
    await mount()
    clickSearch(); await flush()
    expect(root.textContent).toContain('common.loadFailed')
    expect(root.textContent).not.toContain('spare.empty')

    api.querySpareRoom.mockResolvedValue({ success: true, data: [{ name: 'A101', number: 'A101', type: 'study', zone: 'haizhu', classSeating: 12 }] })
    clickRetry(); await flush()
    expect(api.querySpareRoom).toHaveBeenCalledTimes(2)
    expect(root.textContent).not.toContain('common.loadFailed')
    expect(root.textContent).toContain('A101')
  })

  it('does not offer a retry for a permanent business code', async () => {
    api.querySpareRoom.mockRejectedValueOnce(Object.assign(new Error('gone'), { status: 200, businessCode: 40401, response: {} }))
    await mount()
    clickSearch(); await flush()
    expect(root.textContent).not.toContain('common.loadFailed')
    expect([...root.querySelectorAll('button')].some(button => button.textContent.includes('common.retry'))).toBe(false)
    expect(root.textContent).toContain('spare.empty')
  })
})
