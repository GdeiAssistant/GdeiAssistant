import { describe, expect, it } from 'vitest'
import {
  NEWS_TABS,
  getNewsAttachmentTitle,
  getNewsSourceLabel,
} from './newsContent'

describe('news localized content', () => {
  const messages = {
    'news.tab.school': 'Campus News',
    'news.tab.department': 'Department Notices',
    'news.tab.notice': 'Announcements',
    'news.tab.academic': 'Academic Updates',
    'news.defaultTitle': 'News',
    'news.openAttachment': 'Open Attachment'
  }

  const t = (key) => messages[key] ?? key

  it('resolves source labels from translated keys', () => {
    expect(getNewsSourceLabel(1, t)).toBe('Campus News')
    expect(getNewsSourceLabel(4, t)).toBe('Academic Updates')
    expect(getNewsSourceLabel(99, t)).toBe('News')
  })

  it('falls back to translated attachment title', () => {
    expect(getNewsAttachmentTitle('：', t)).toBe('Open Attachment')
  })

  it('exposes the four news category tabs in order', () => {
    expect(NEWS_TABS.map((tab) => tab.type)).toEqual([1, 2, 3, 4])
  })
})
