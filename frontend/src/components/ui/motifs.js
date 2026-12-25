export const EMPTY_CATEGORY_MOTIFS = Object.freeze({
  study: Object.freeze({ motif: 'rams', height: '112px' }),
  life: Object.freeze({ motif: 'qilou', height: '96px' }),
  community: Object.freeze({ motif: 'frangipani', height: '100px' }),
  messages: Object.freeze({ motif: 'tower', height: '132px' }),
  'no-results': Object.freeze({ motif: 'chenjiaci', height: '104px' }),
  error: Object.freeze({ motif: 'diaolou', height: '124px' }),
  done: Object.freeze({ motif: 'lion', height: '112px' }),
})

export const EMPTY_CATEGORIES = Object.freeze(Object.keys(EMPTY_CATEGORY_MOTIFS))

const DATE_ONLY_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/

export function resolveSeasonDate(now) {
  if (now == null) return new Date()
  if (now instanceof Date) {
    return Number.isNaN(now.getTime()) ? new Date() : now
  }
  if (typeof now === 'string') {
    const match = DATE_ONLY_PATTERN.exec(now.trim())
    if (match) {
      return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]))
    }
  }
  const parsed = new Date(now)
  return Number.isNaN(parsed.getTime()) ? new Date() : parsed
}

export function isKapokSeason(now) {
  const date = resolveSeasonDate(now)
  const month = date.getMonth()
  // February (1) 1 through March (2) 31 inclusive.
  return month === 1 || month === 2
}
