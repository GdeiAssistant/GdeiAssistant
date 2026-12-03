import { describe, expect, it } from 'vitest'
import { isTemporaryFailure } from './loadError'

const rejected = (status, businessCode) => Object.assign(new Error('synthetic'), { status, businessCode, response: {} })

describe('temporary failures', () => {
  it('offers a retry only when the same request may succeed', () => {
    expect(isTemporaryFailure(new Error('network'))).toBe(true)
    expect(isTemporaryFailure(new TypeError('unexpected data'))).toBe(true)
    for (const [status, code] of [[500], [503], [429], [200, 50001], [200, 50301]]) expect(isTemporaryFailure(rejected(status, code))).toBe(true)
    for (const [status, code] of [[404], [403], [200, 40401], [200, 40402], [200, undefined], [200, null]]) expect(isTemporaryFailure(rejected(status, code))).toBe(false)
  })
})
