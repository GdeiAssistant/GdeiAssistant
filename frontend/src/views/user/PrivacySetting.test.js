import { createApp, nextTick } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const api = vi.hoisted(() => ({ getPrivacySettings: vi.fn(), updatePrivacySettings: vi.fn() }))
vi.mock('../../api/privacy.js', () => api)
vi.mock('vue-router', () => ({ useRouter: () => ({ back: vi.fn() }) }))
vi.mock('vue-i18n', async original => ({ ...(await original()), useI18n: () => ({ t: key => key }) }))

import PrivacySetting from './PrivacySetting.vue'

const flush = async () => { for (let i = 0; i < 6; i++) await Promise.resolve(); await nextTick() }
let app, root

async function mount() {
  root = document.createElement('div'); document.body.append(root)
  app = createApp(PrivacySetting)
  app.component('RouterLink', { template: '<a><slot /></a>' })
  app.config.globalProperties.$t = key => key
  app.mount(root); await flush()
}

describe('privacy settings', () => {
  beforeEach(() => vi.clearAllMocks())
  afterEach(() => { app?.unmount(); root?.remove() })

  it('offers no switch until the real settings are known', async () => {
    api.getPrivacySettings.mockRejectedValueOnce(new Error('synthetic outage'))
    await mount()
    expect(root.textContent).toContain('common.loadFailed')
    expect(root.querySelectorAll('input[type=checkbox]')).toHaveLength(0)

    api.getPrivacySettings.mockResolvedValue({ success: true, data: { facultyOpen: false, majorOpen: true } })
    api.updatePrivacySettings.mockResolvedValue({ success: true })
    ;[...root.querySelectorAll('button')].find(button => button.textContent.includes('common.retry')).click()
    await flush()
    const switches = root.querySelectorAll('input[type=checkbox]')
    expect(switches.length).toBeGreaterThan(0)
    switches[0].dispatchEvent(new Event('change')); await flush()
    expect(api.updatePrivacySettings.mock.calls[0][0]).toMatchObject({ facultyOpen: true, majorOpen: true })
  })
})
