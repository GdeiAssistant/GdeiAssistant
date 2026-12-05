import { describe, expect, it } from 'vitest'
import { countPendingDelivery, filterEntries, selectChecklistItems } from './homeChecklist'

const t = (key, params = {}) => {
  const templates = {
    'home.todoDelivery': '待完成的快递代取',
    'home.todoDeliveryMeta': '共 {count} 单',
    'home.todoTagDelivery': '代取',
    'home.todoInteraction': '未读互动消息',
    'home.todoService': '未读服务通知',
    'home.todoAnnouncements': '未读通知公告',
    'home.todoUnread': '{count} 条未读',
    'home.todoTagMessage': '消息',
    'home.todoTagNotice': '公告'
  }
  return (templates[key] ?? key).replace(/\{(\w+)\}/g, (_, name) => String(params[name] ?? ''))
}

describe('selectChecklistItems', () => {
  it('builds only items with real pending data', () => {
    const items = selectChecklistItems({ interaction: 2, announcement: 1, deliveryPending: 3 }, t)
    expect(items.map((item) => item.key)).toEqual(['delivery', 'interaction', 'announcement'])
    expect(items[0]).toMatchObject({ meta: '共 3 单', to: '/delivery/mine' })
    expect(items[1].meta).toBe('2 条未读')
  })

  it('returns no items for zero, missing or failed counts', () => {
    expect(selectChecklistItems({}, t)).toEqual([])
    expect(selectChecklistItems({ interaction: 0, service: -1, announcement: '2' }, t)).toEqual([])
    expect(selectChecklistItems({ interaction: 2, errors: { interaction: true } }, t)).toEqual([])
  })

  it('never renders placeholder rows for unknown payloads', () => {
    expect(selectChecklistItems(null, t)).toEqual([])
    expect(selectChecklistItems({ interaction: 1.5, service: NaN, deliveryPending: '3' }, t)).toEqual([])
  })
})

describe('countPendingDelivery', () => {
  it('counts published and accepted orders still in progress', () => {
    expect(countPendingDelivery({
      published: [{ state: 0 }, { state: 2 }],
      accepted: [{ state: 1 }, { state: 1 }]
    })).toBe(3)
  })

  it('ignores malformed lists and orders', () => {
    expect(countPendingDelivery(null)).toBe(0)
    expect(countPendingDelivery({ published: null, accepted: [null, {}] })).toBe(0)
  })
})

describe('filterEntries', () => {
  const entries = [
    { title: '课表查询', description: '查看本周课程', category: 'service' },
    { title: '二手交易', description: '校园闲置', category: 'life' }
  ]

  it('filters by category and query across title and description', () => {
    expect(filterEntries(entries, 'life', '').map((entry) => entry.title)).toEqual(['二手交易'])
    expect(filterEntries(entries, 'all', '课程').map((entry) => entry.title)).toEqual(['课表查询'])
    expect(filterEntries(entries, 'all', '  ')).toHaveLength(2)
    expect(filterEntries(entries, 'service', '闲置')).toEqual([])
  })
})
