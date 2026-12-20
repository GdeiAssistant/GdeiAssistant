import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/utils/request', () => ({ default: { get: vi.fn() } }))

import { normalizeSchools, REMEMBERED_SCHOOL_KEY, useSchoolPicker } from './useSchoolPicker.js'

const gdei = { id: 'gdei', name: 'Default School', capabilities: ['academic'], isDefault: true }
const example = { id: 'example', name: 'Example University', capabilities: [], isDefault: false, experimental: true }
const other = { id: 'other', name: 'Other Example College', capabilities: ['academic'], isDefault: false }

function memoryStorage(initial = {}) {
  const store = { ...initial }
  return {
    store,
    getItem: (key) => store[key] ?? null,
    setItem: (key, value) => { store[key] = String(value) },
    removeItem: (key) => { delete store[key] }
  }
}

function picker(response, storage = memoryStorage()) {
  const fetchSchools = typeof response === 'function' ? response : vi.fn().mockResolvedValue(response)
  return { storage, fetchSchools, ...useSchoolPicker({ fetchSchools, storage }) }
}

describe('normalizeSchools', () => {
  it('drops malformed and duplicate entries and fills missing names', () => {
    expect(normalizeSchools(null)).toEqual([])
    expect(normalizeSchools([null, { id: '' }, { id: 'a', name: ' ', capabilities: 'x' }, { id: 'a', name: 'dup' }, { id: 'b', name: 'B', capabilities: ['x', 1], isDefault: 'yes', experimental: 'true' }]))
      .toEqual([
        { id: 'a', name: 'a', capabilities: [], isDefault: false, experimental: false },
        { id: 'b', name: 'B', capabilities: ['x'], isDefault: false, experimental: false }
      ])
  })
})

describe('useSchoolPicker loading', () => {
  it('shows nothing and sends no schoolId before the list loads', () => {
    const p = picker({ data: [gdei, example] })
    expect(p.showPicker.value).toBe(false)
    expect(p.loginSchoolId()).toBeUndefined()
  })

  it('shows the picker for more than one school and preselects the default', async () => {
    const p = picker({ success: true, data: [example, gdei] })
    await p.loadSchools()
    expect(p.showPicker.value).toBe(true)
    expect(p.selectedId.value).toBe('gdei')
    expect(p.isExperimental.value).toBe(false)
    expect(p.loginSchoolId()).toBeUndefined()
  })

  it('falls back to the first school when none is flagged default', async () => {
    const p = picker({ data: [example, other] })
    await p.loadSchools()
    expect(p.selectedId.value).toBe('example')
  })

  it('hides the picker for a single school and never sends schoolId', async () => {
    const p = picker({ data: [example] })
    await p.loadSchools()
    expect(p.showPicker.value).toBe(false)
    expect(p.loginSchoolId()).toBeUndefined()
  })

  it('treats an empty list like the old page', async () => {
    const p = picker({ data: [] })
    await p.loadSchools()
    expect(p.showPicker.value).toBe(false)
    expect(p.loginSchoolId()).toBeUndefined()
  })

  it('swallows request failures and keeps the old behaviour', async () => {
    const p = picker(vi.fn().mockRejectedValue(new Error('offline')))
    await expect(p.loadSchools()).resolves.toBeUndefined()
    expect(p.showPicker.value).toBe(false)
    expect(p.loginSchoolId()).toBeUndefined()
  })
})

describe('useSchoolPicker demo school', () => {
  const demo = { id: 'demo', name: 'Demo', capabilities: ['academic'], isDefault: false }

  it('treats [gdei, demo] like a single school: no picker, no schoolId', async () => {
    const p = picker({ data: [gdei, demo] })
    await p.loadSchools()
    expect(p.showPicker.value).toBe(false)
    expect(p.schools.value.map((school) => school.id)).toEqual(['gdei'])
    expect(p.loginSchoolId()).toBeUndefined()
  })

  it('offers only gdei and example from [gdei, demo, example]', async () => {
    const p = picker({ data: [gdei, demo, example] })
    await p.loadSchools()
    expect(p.showPicker.value).toBe(true)
    expect(p.schools.value.map((school) => school.id)).toEqual(['gdei', 'example'])
    p.selectSchool('demo')
    expect(p.loginSchoolId()).toBeUndefined()
  })

  it('clears a remembered demo id', async () => {
    const p = picker({ data: [gdei, demo, example] }, memoryStorage({ [REMEMBERED_SCHOOL_KEY]: 'demo' }))
    await p.loadSchools()
    expect(p.selectedId.value).toBe('gdei')
    expect(p.storage.store[REMEMBERED_SCHOOL_KEY]).toBeUndefined()
  })
})

describe('useSchoolPicker selection', () => {
  it('sends schoolId only for a non-default school and flags sign-in-only schools', async () => {
    const p = picker({ data: [gdei, example, other] })
    await p.loadSchools()
    p.selectSchool('example')
    expect(p.loginSchoolId()).toBe('example')
    expect(p.isExperimental.value).toBe(true)
    expect(p.signInOnly.value).toBe(true)
    p.selectSchool('other')
    expect(p.isExperimental.value).toBe(false)
    expect(p.loginSchoolId()).toBe('other')
    expect(p.signInOnly.value).toBe(false)
    p.selectSchool('gdei')
    expect(p.loginSchoolId()).toBeUndefined()
    expect(p.isExperimental.value).toBe(false)
  })

  it('restores a remembered school that is still offered', async () => {
    const p = picker({ data: [gdei, example] }, memoryStorage({ [REMEMBERED_SCHOOL_KEY]: 'example' }))
    await p.loadSchools()
    expect(p.selectedId.value).toBe('example')
    expect(p.storage.store[REMEMBERED_SCHOOL_KEY]).toBe('example')
  })

  it('clears a remembered school that is no longer offered', async () => {
    const p = picker({ data: [gdei, other] }, memoryStorage({ [REMEMBERED_SCHOOL_KEY]: 'example' }))
    await p.loadSchools()
    expect(p.selectedId.value).toBe('gdei')
    expect(p.storage.store[REMEMBERED_SCHOOL_KEY]).toBeUndefined()
  })

  it('keeps the remembered school when the list could not be loaded', async () => {
    const p = picker(vi.fn().mockRejectedValue(new Error('offline')), memoryStorage({ [REMEMBERED_SCHOOL_KEY]: 'example' }))
    await p.loadSchools()
    expect(p.storage.store[REMEMBERED_SCHOOL_KEY]).toBe('example')
  })

  it('remembers only a non-default school after success', () => {
    const p = picker({ data: [] })
    p.rememberSchool('example')
    expect(p.storage.store[REMEMBERED_SCHOOL_KEY]).toBe('example')
    p.rememberSchool(undefined)
    expect(p.storage.store[REMEMBERED_SCHOOL_KEY]).toBeUndefined()
  })

  it('survives storage that throws', async () => {
    const broken = { getItem: () => { throw new Error('denied') }, setItem: () => { throw new Error('denied') }, removeItem: () => { throw new Error('denied') } }
    const p = picker({ data: [gdei, example] }, broken)
    await p.loadSchools()
    expect(p.selectedId.value).toBe('gdei')
    expect(() => p.rememberSchool('example')).not.toThrow()
  })
})

describe('useSchoolPicker SCHOOL_NOT_AVAILABLE', () => {
  it('recognises the error code', () => {
    const p = picker({ data: [] })
    expect(p.isSchoolUnavailableError({ errorCode: 'SCHOOL_NOT_AVAILABLE' })).toBe(true)
    expect(p.isSchoolUnavailableError({ errorCode: 'OTHER' })).toBe(false)
    expect(p.isSchoolUnavailableError(undefined)).toBe(false)
  })

  it('refreshes the list once, forgets the school and falls back when it is gone', async () => {
    const fetchSchools = vi.fn()
      .mockResolvedValueOnce({ data: [gdei, example, other] })
      .mockResolvedValueOnce({ data: [gdei, other] })
    const p = picker(fetchSchools, memoryStorage({ [REMEMBERED_SCHOOL_KEY]: 'example' }))
    await p.loadSchools()
    expect(p.selectedId.value).toBe('example')
    await p.handleSchoolUnavailable('example')
    expect(fetchSchools).toHaveBeenCalledTimes(2)
    expect(p.unavailableSchool.value).toEqual({ id: 'example', name: 'Example University' })
    expect(p.selectedId.value).toBe('gdei')
    expect(p.selectionInvalid.value).toBe(false)
    expect(p.storage.store[REMEMBERED_SCHOOL_KEY]).toBeUndefined()
    p.selectSchool('other')
    expect(p.unavailable.value).toBe(false)
  })

  it('keeps the selection marked invalid when the school is still listed', async () => {
    const p = picker({ data: [gdei, example] })
    await p.loadSchools()
    p.selectSchool('example')
    await p.handleSchoolUnavailable('example')
    expect(p.selectedId.value).toBe('example')
    expect(p.selectionInvalid.value).toBe(true)
  })

  it('keeps the current list when the refresh fails', async () => {
    const fetchSchools = vi.fn()
      .mockResolvedValueOnce({ data: [gdei, example] })
      .mockRejectedValueOnce(new Error('offline'))
    const p = picker(fetchSchools)
    await p.loadSchools()
    p.selectSchool('example')
    await p.handleSchoolUnavailable('example')
    expect(p.showPicker.value).toBe(true)
    expect(p.selectedId.value).toBe('example')
  })

  it('names the default school when the request carried no schoolId', async () => {
    const p = picker({ data: [gdei, example] })
    await p.loadSchools()
    await p.handleSchoolUnavailable(undefined)
    expect(p.unavailableSchool.value).toEqual({ id: 'gdei', name: 'Default School' })
  })
})

beforeEach(() => {
  vi.clearAllMocks()
})
