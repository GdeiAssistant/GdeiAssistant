import chenjiaciSvg from '@/assets/illustrations/chenjiaci.svg?raw'
import diaolouSvg from '@/assets/illustrations/diaolou.svg?raw'
import frangipaniSvg from '@/assets/illustrations/frangipani.svg?raw'
import kapokSvg from '@/assets/illustrations/kapok.svg?raw'
import lionSvg from '@/assets/illustrations/lion.svg?raw'
import qilouSvg from '@/assets/illustrations/qilou.svg?raw'
import ramsSvg from '@/assets/illustrations/rams.svg?raw'
import skylineSvg from '@/assets/illustrations/skyline.svg?raw'
import towerSvg from '@/assets/illustrations/tower.svg?raw'

export const MOTIF_SOURCES = Object.freeze({
  rams: ramsSvg,
  qilou: qilouSvg,
  frangipani: frangipaniSvg,
  tower: towerSvg,
  chenjiaci: chenjiaciSvg,
  diaolou: diaolouSvg,
  lion: lionSvg,
  kapok: kapokSvg,
  skyline: skylineSvg,
})

export const MOTIF_NAMES = Object.freeze(Object.keys(MOTIF_SOURCES))

export const EMPTY_CATEGORY_MOTIFS = Object.freeze({
  study: Object.freeze({ motif: 'rams', width: '104px', height: 'auto' }),
  life: Object.freeze({ motif: 'qilou', width: '148px', height: 'auto' }),
  community: Object.freeze({ motif: 'frangipani', width: '110px', height: 'auto' }),
  messages: Object.freeze({ motif: 'tower', width: '40px', height: '150px' }),
  'no-results': Object.freeze({ motif: 'chenjiaci', width: '150px', height: 'auto' }),
  error: Object.freeze({ motif: 'diaolou', width: '70px', height: '138px' }),
  done: Object.freeze({ motif: 'lion', width: '104px', height: 'auto' }),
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
