import { featureGroupOf } from '@/constants/featureGroups'

/** School of the signed-in account; absent for the default school and for older sessions. */
export const SESSION_SCHOOL_KEY = 'gdei_session_school'

const COMMUNITY_FEATURES = new Set(['ershou', 'delivery', 'lostandfound'])

export function saveSessionSchool(school, storage = globalThis?.localStorage) {
  try {
    if (school && !school.isDefault) {
      storage?.setItem?.(SESSION_SCHOOL_KEY, JSON.stringify({ id: school.id, capabilities: school.capabilities }))
    } else {
      storage?.removeItem?.(SESSION_SCHOOL_KEY)
    }
  } catch (_) {
    // Without storage the page simply shows every entry, as before.
  }
}

export function readSessionSchool(storage = globalThis?.localStorage) {
  try {
    const school = JSON.parse(storage?.getItem?.(SESSION_SCHOOL_KEY) || 'null')
    return school && typeof school.id === 'string' && Array.isArray(school.capabilities) ? school : null
  } catch (_) {
    return null
  }
}

/**
 * Same rule as the Android and iOS apps: other schools get grades and timetable when their adapter
 * supports them, plus the community. Everything else depends on GDEI systems.
 */
export function supportsFeature(featureId, school = readSessionSchool()) {
  if (!school) return true
  if (featureId === 'grade' || featureId === 'schedule') return school.capabilities.includes('academic')
  return featureGroupOf(featureId) === 'social' || COMMUNITY_FEATURES.has(featureId)
}
