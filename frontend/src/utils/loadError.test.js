import { describe, expect, it } from 'vitest'
import { isTemporaryFailure } from './loadError'

const rejected = (status, businessCode) => Object.assign(new Error('synthetic'), { status, businessCode, response: {} })

describe('temporary failures', () => {
  it('treats a missing response as temporary', () => {
    expect(isTemporaryFailure(new Error('network'))).toBe(true)
    expect(isTemporaryFailure(new TypeError('unexpected data'))).toBe(true)
  })

  it('treats HTTP 429 and >= 500 as temporary', () => {
    for (const status of [429, 500, 502, 503]) expect(isTemporaryFailure(rejected(status, undefined))).toBe(true)
  })

  it.each([50001, 50301, 50502])('treats the temporary business code %s as temporary', (code) => {
    expect(isTemporaryFailure(rejected(200, code))).toBe(true)
  })

  it.each([50002, 50003, 50401, 50501, 40401])('does not treat the permanent business code %s as temporary', (code) => {
    expect(isTemporaryFailure(rejected(200, code))).toBe(false)
  })

  it('does not treat a code-less business failure as temporary', () => {
    for (const code of [undefined, null]) expect(isTemporaryFailure(rejected(200, code))).toBe(false)
  })
})
