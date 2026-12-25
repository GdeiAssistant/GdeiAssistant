/**
 * Newest entry of each community module for the home page. Only real entries are listed: an empty,
 * failed or malformed feed drops its module.
 */
const text = (value) => (typeof value === 'string' ? value.trim() : '')
const first = (feed) => (Array.isArray(feed) && feed[0] && typeof feed[0] === 'object' ? feed[0] : null)
const yuan = (value) => (Number.isFinite(Number(value)) && value !== null && value !== '' ? `¥${Number(value)}` : '')

const PICKERS = {
  ershou: (item) => ({ title: text(item.name), price: yuan(item.price), meta: text(item.location), to: `/marketplace/detail/${item.id}` }),
  delivery: (item) => ({ id: item.orderId, title: text(item.pickupLocation), price: yuan(item.price), meta: text(item.orderTime), to: `/delivery/detail/${item.orderId}` }),
  lostandfound: (item) => ({ title: text(item.name), meta: text(item.location), to: `/lostandfound/detail/${item.id}` }),
  // Voice notes have no text to preview.
  secret: (item) => ({ title: item.type === 0 ? text(item.content) : '', meta: '', to: `/secret/detail/${item.id}` })
}

export function selectCampusLife(feeds, t) {
  return Object.entries(PICKERS).flatMap(([module, pick]) => {
    const item = first(feeds?.[module])
    if (!item) return []
    const { title, price = '', meta, to, id = item.id } = pick(item)
    return title && id != null ? [{ id: module, module: t(`feature.${module}.name`), title, price, meta, to }] : []
  })
}
