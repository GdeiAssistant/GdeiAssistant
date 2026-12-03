import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useToast } from './useToast'

describe('toast queue', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => { vi.runAllTimers(); vi.useRealTimers() })

  it('shows one copy of an error that is already visible', () => {
    const { toasts, error, success } = useToast()
    error('synthetic outage'); error('synthetic outage'); error('another problem')
    success('saved'); success('saved')
    expect(toasts.value.map(t => t.message)).toEqual(['synthetic outage', 'another problem', 'saved', 'saved'])
    vi.advanceTimersByTime(3000)
    error('synthetic outage')
    expect(toasts.value.map(t => t.message)).toEqual(['synthetic outage'])
  })
})
