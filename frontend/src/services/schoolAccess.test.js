import { describe, expect, it } from 'vitest'
import { ALL_FEATURES } from '@/constants/features'
import { readSessionSchool, saveSessionSchool, SESSION_SCHOOL_KEY, supportsFeature } from './schoolAccess'

function memoryStorage() {
  const map = new Map()
  return {
    getItem: (key) => map.get(key) ?? null,
    setItem: (key, value) => map.set(key, value),
    removeItem: (key) => map.delete(key)
  }
}

const visible = (school) => ALL_FEATURES.map((feature) => feature.id).filter((id) => supportsFeature(id, school))
const COMMUNITY = ['ershou', 'delivery', 'lostandfound', 'secret', 'dating', 'express', 'topic', 'photograph']

describe('school access', () => {
  it('keeps every feature for the default school', () => {
    expect(visible(null)).toHaveLength(ALL_FEATURES.length)
  })

  it('offers timetable, grades and community to an academic school', () => {
    expect(visible({ id: 'other', capabilities: ['academic'] })).toEqual(['grade', 'schedule', ...COMMUNITY])
  })

  it('offers only the community to a sign-in-only school', () => {
    expect(visible({ id: 'other', capabilities: [] })).toEqual(COMMUNITY)
  })

  it('stores other schools and forgets them after a default-school login', () => {
    const storage = memoryStorage()
    saveSessionSchool({ id: 'other', name: 'Other', capabilities: ['academic'], isDefault: false }, storage)
    expect(readSessionSchool(storage)).toEqual({ id: 'other', capabilities: ['academic'] })
    saveSessionSchool({ id: 'gdei', capabilities: ['academic', 'card'], isDefault: true }, storage)
    expect(readSessionSchool(storage)).toBeNull()
  })

  it('ignores malformed stored values', () => {
    const storage = memoryStorage()
    storage.setItem(SESSION_SCHOOL_KEY, '{"id":1}')
    expect(readSessionSchool(storage)).toBeNull()
    storage.setItem(SESSION_SCHOOL_KEY, 'not json')
    expect(readSessionSchool(storage)).toBeNull()
  })
})
