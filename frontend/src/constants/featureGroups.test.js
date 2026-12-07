import { describe, expect, it } from 'vitest'
import { ALL_FEATURES } from './features'
import { FEATURE_GROUPS, featureGroupOf } from './featureGroups'

describe('feature groups', () => {
  it('puts second-hand, lost-and-found and errands under life services', () => {
    for (const id of ['ershou', 'lostandfound', 'delivery', 'card', 'data']) {
      expect(featureGroupOf(id)).toBe('life')
    }
  })

  it('keeps only the social modules under social', () => {
    expect([...FEATURE_GROUPS.social].sort()).toEqual(['dating', 'express', 'photograph', 'secret', 'topic'])
  })

  it('assigns every feature to exactly one group', () => {
    const grouped = Object.values(FEATURE_GROUPS).flat()
    expect(new Set(grouped).size).toBe(grouped.length)
    for (const feature of ALL_FEATURES) {
      expect(grouped).toContain(feature.id)
    }
  })
})
