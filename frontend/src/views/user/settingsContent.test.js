import { describe, expect, it } from 'vitest'
import { createPrivacyItems } from './settingsContent'

describe('settings localized content', () => {
  const messages = {
    'privacy.field.faculty': 'Show my faculty',
    'privacy.field.cache': 'Allow academic data cache'
  }

  const t = (key) => messages[key] ?? key

  it('builds localized privacy items for effective settings', () => {
    const items = createPrivacyItems(t)
    expect(items).toHaveLength(8)
    expect(items[0]).toEqual({ key: 'faculty', name: 'Show my faculty', status: false })
    expect(items.at(-1)).toEqual({ key: 'cache', name: 'Allow academic data cache', status: false })
  })
})
