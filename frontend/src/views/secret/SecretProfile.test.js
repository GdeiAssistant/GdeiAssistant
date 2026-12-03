import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const api = vi.hoisted(() => ({ getSecretProfilePage0: vi.fn(), getSecretProfilePage: vi.fn() }))
vi.mock('../../api/secretEndpoints.js', () => api)
vi.mock('vue-router', () => ({ useRouter: () => ({ back: vi.fn(), push: vi.fn() }) }))
vi.mock('vue-i18n', async original => ({ ...(await original()), useI18n: () => ({ t: key => key }) }))

import SecretProfile from './Profile.vue'

const flush = async () => { for (let i = 0; i < 6; i++) await Promise.resolve(); await nextTick() }
let app, root

async function mount() {
  root = document.createElement('div'); document.body.append(root)
  app = createApp(SecretProfile)
  app.mount(root); await flush()
}
const clickRetry = () => [...root.querySelectorAll('button')].find(button => button.textContent.includes('common.retry')).click()

describe('secret profile load failure', () => {
  beforeEach(() => vi.clearAllMocks())
  afterEach(() => { app?.unmount(); root?.remove() })

  it('does not look like an empty list, and retry recovers', async () => {
    api.getSecretProfilePage0.mockRejectedValueOnce(new Error('synthetic outage'))
    await mount()
    expect(root.textContent).toContain('common.loadFailed')
    expect(root.textContent).not.toContain('secret.profile.empty')

    api.getSecretProfilePage0.mockResolvedValue({ data: [{ id: 1, type: 0, content: 'my secret' }] })
    clickRetry(); await flush()
    expect(api.getSecretProfilePage0).toHaveBeenCalledTimes(2)
    expect(root.textContent).not.toContain('common.loadFailed')
    expect(root.textContent).toContain('my secret')
  })

  it('keeps the empty state for a successful empty response', async () => {
    api.getSecretProfilePage0.mockResolvedValue({ data: [] })
    await mount()
    expect(root.textContent).toContain('secret.profile.empty')
    expect(root.textContent).not.toContain('common.loadFailed')
  })
})
