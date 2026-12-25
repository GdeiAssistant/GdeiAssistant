import { describe, expect, it } from 'vitest'
import { selectCampusLife } from './homeCampusLife'

const t = (key) => key

describe('selectCampusLife', () => {
  it('lists the newest real entry of every module', () => {
    const items = selectCampusLife({
      ershou: [{ id: 1, name: '台灯', price: 30, location: '南苑' }, { id: 2, name: '旧' }],
      delivery: [{ orderId: 9, pickupLocation: '菜鸟驿站', price: 4.5, orderTime: '2026-03-15 12:08', deliveryAddress: '南苑 307' }],
      lostandfound: [{ id: 3, name: '身份证', location: '图书馆四楼' }],
      secret: [{ id: 4, type: 0, content: '晚安' }]
    }, t)
    expect(items.map((item) => [item.id, item.title, item.price, item.meta, item.to])).toEqual([
      ['ershou', '台灯', '¥30', '南苑', '/marketplace/detail/1'],
      ['delivery', '菜鸟驿站', '¥4.5', '2026-03-15 12:08', '/delivery/detail/9'],
      ['lostandfound', '身份证', '', '图书馆四楼', '/lostandfound/detail/3'],
      ['secret', '晚安', '', '', '/secret/detail/4']
    ])
    expect(JSON.stringify(items)).not.toContain('307')
  })

  it('drops failed, empty and voice-only modules', () => {
    expect(selectCampusLife({ ershou: null, delivery: [], lostandfound: [{ id: 3 }], secret: [{ id: 4, type: 1, content: 'x' }] }, t)).toEqual([])
    expect(selectCampusLife(undefined, t)).toEqual([])
  })
})
