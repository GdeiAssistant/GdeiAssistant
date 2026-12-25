/**
 * 首页「还要做」清单的数据整理。
 *
 * 清单只用现有接口真实返回的待办数据：未读消息、未读公告、待完成的
 * 快递代取。任何一项缺失或请求失败都不补占位内容，整段在无数据时隐藏。
 */

function validCount(value) {
  return Number.isInteger(value) && value > 0
}

function unreadCount(value, failed) {
  return failed ? 0 : validCount(value) ? value : 0
}

/**
 * @param {object} input
 * @param {number} input.interaction 未读互动消息
 * @param {number} input.service 未读服务通知
 * @param {number} input.announcement 未读通知公告
 * @param {number} input.deliveryPending 待完成的快递代取单数
 * @param {object} [input.errors] useMessageUnread 的请求失败标记
 * @param {(key: string, params?: object) => string} t
 * @returns {Array<{ key: string, count: number, title: string, meta: string, tag: string, to: string }>}
 */
export function selectChecklistItems(input, t) {
  const source = input && typeof input === 'object' ? input : {}
  const errors = source.errors && typeof source.errors === 'object' ? source.errors : {}
  const items = []

  const deliveryPending = validCount(source.deliveryPending) ? source.deliveryPending : 0
  if (deliveryPending > 0) {
    items.push({
      key: 'delivery',
      count: deliveryPending,
      title: t('home.todoDelivery'),
      meta: t('home.todoDeliveryMeta', { count: deliveryPending }),
      tag: t('home.todoTagDelivery'),
      to: '/delivery/mine'
    })
  }

  const interaction = unreadCount(source.interaction, errors.interaction)
  if (interaction > 0) {
    items.push({
      key: 'interaction',
      count: interaction,
      title: t('home.todoInteraction'),
      meta: t('home.todoUnread', { count: interaction }),
      tag: t('home.todoTagMessage'),
      to: '/info/interactions'
    })
  }

  const service = unreadCount(source.service, errors.service)
  if (service > 0) {
    items.push({
      key: 'service',
      count: service,
      title: t('home.todoService'),
      meta: t('home.todoUnread', { count: service }),
      tag: t('home.todoTagMessage'),
      to: '/info/services'
    })
  }

  const announcement = unreadCount(source.announcement, errors.announcement)
  if (announcement > 0) {
    items.push({
      key: 'announcement',
      count: announcement,
      title: t('home.todoAnnouncements'),
      meta: t('home.todoUnread', { count: announcement }),
      tag: t('home.todoTagNotice'),
      to: '/info/announcements'
    })
  }

  return items.slice(0, 4)
}

/** Pending delivery orders: state 0 (waiting) or 1 (accepted, in progress). */
export function countPendingDelivery(data) {
  if (!data || typeof data !== 'object') return 0
  const lists = [data.published, data.accepted]
  let count = 0
  for (const list of lists) {
    if (!Array.isArray(list)) continue
    for (const order of list) {
      if (!order || typeof order !== 'object') continue
      const state = order.state ?? order.status
      if (state === 0 || state === 1) count++
    }
  }
  return count
}

/**
 * Search and category filtering for the campus entry list.
 * @param {Array<{ title: string, description: string, category: string }>} entries
 * @param {string} category 'all' | section id
 * @param {string} query
 */
export function filterEntries(entries, category = 'all', query = '') {
  const list = Array.isArray(entries) ? entries : []
  const term = String(query || '').trim().toLowerCase()
  return list.filter((entry) => {
    if (!entry) return false
    if (category !== 'all' && entry.category !== category) return false
    if (!term) return true
    const haystack = `${entry.title || ''} ${entry.description || ''}`.toLowerCase()
    return haystack.includes(term)
  })
}
