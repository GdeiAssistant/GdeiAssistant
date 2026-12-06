export const NEWS_TABS = [
  { type: 1, labelKey: 'news.tab.school', iconKey: 'school' },
  { type: 2, labelKey: 'news.tab.department', iconKey: 'department' },
  { type: 3, labelKey: 'news.tab.notice', iconKey: 'notice' },
  { type: 4, labelKey: 'news.tab.academic', iconKey: 'academic' }
]

export function getNewsSourceLabel(type, t) {
  switch (Number(type)) {
    case 1:
      return t('news.tab.school')
    case 2:
      return t('news.tab.department')
    case 3:
      return t('news.tab.notice')
    case 4:
      return t('news.tab.academic')
    default:
      return t('news.defaultTitle')
  }
}

export function getNewsAttachmentTitle(rawTitle, t) {
  const title = String(rawTitle || '').trim().replace(/[：:]+$/, '')
  return title || t('news.openAttachment')
}
