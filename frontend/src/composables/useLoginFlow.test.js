import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ref } from 'vue'

const mocks = vi.hoisted(() => ({
  login: vi.fn(),
  push: vi.fn(),
  error: vi.fn(),
  loading: vi.fn(),
  hideLoading: vi.fn()
}))

vi.mock('vue-router', () => ({ useRoute: () => ({ query: { redirect: '/grade' } }), useRouter: () => ({ push: mocks.push }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key, locale: ref('en') }) }))
vi.mock('@/api/user.js', () => ({ login: mocks.login }))
vi.mock('@/composables/useToast', () => ({ useToast: () => ({ error: mocks.error, loading: mocks.loading, hideLoading: mocks.hideLoading }) }))
vi.mock('@/composables/useSocialRealtime.js', () => ({ resetSocialRealtimeOnAuthChange: vi.fn() }))

import { useLoginFlow } from './useLoginFlow.js'
import { MOCK_ACCOUNT_PASSWORD, MOCK_ACCOUNT_USERNAME } from '@/constants/mock.js'

function fakeSchool(schoolId) {
  return {
    selectedSchool: ref(null),
    loginSchoolId: () => schoolId,
    rememberSchool: vi.fn(),
    isSchoolUnavailableError: () => false,
    handleSchoolUnavailable: vi.fn(),
    showPicker: ref(false),
    unavailableSchool: ref(null)
  }
}

const form = { username: ' student ', password: 'synthetic', policyConsent: true, campusCredentialConsent: true }

beforeEach(() => {
  for (const fn of Object.values(mocks)) fn.mockReset()
  localStorage.clear()
  mocks.login.mockResolvedValue({ code: 200, data: { token: 'synthetic-token' } })
})

describe('useLoginFlow', () => {
  it('validates before sending anything', async () => {
    const flow = useLoginFlow({ school: fakeSchool(), focusSchoolPicker: vi.fn() })
    await flow.submitCredentials({ ...form, password: ' ' })
    await flow.submitCredentials({ ...form, policyConsent: false })
    expect(mocks.login).not.toHaveBeenCalled()
    expect(mocks.error.mock.calls).toEqual([['loginPage.incompleteFields'], ['loginPage.policyConsentRequired']])
  })

  it('sends the unchanged consent body in the original key order and redirects', async () => {
    const school = fakeSchool(undefined)
    const flow = useLoginFlow({ school, focusSchoolPicker: vi.fn() })
    await flow.submitCredentials(form)
    expect(mocks.login).toHaveBeenCalledWith('student', 'synthetic', {
      campusCredentialConsent: true, consentScene: 'LOGIN', policyDate: '2026-10-07', effectiveDate: '2026-10-14'
    })
    expect(Object.keys(mocks.login.mock.calls[0][2])).toEqual(['campusCredentialConsent', 'consentScene', 'policyDate', 'effectiveDate'])
    expect(localStorage.getItem('token')).toBe('synthetic-token')
    expect(school.rememberSchool).toHaveBeenCalledWith(undefined)
    expect(mocks.push).toHaveBeenCalledWith('/grade')
  })

  it('appends schoolId last for a non-default school', async () => {
    const flow = useLoginFlow({ school: fakeSchool('example'), focusSchoolPicker: vi.fn() })
    await flow.submitCredentials(form)
    expect(Object.keys(mocks.login.mock.calls[0][2]).at(-1)).toBe('schoolId')
    expect(mocks.login.mock.calls[0][2].schoolId).toBe('example')
  })

  it('keeps the demo entry free of consent metadata and school', async () => {
    const school = fakeSchool('example')
    const flow = useLoginFlow({ school, focusSchoolPicker: vi.fn() })
    await flow.enterDemo()
    expect(mocks.login).toHaveBeenCalledWith(MOCK_ACCOUNT_USERNAME, MOCK_ACCOUNT_PASSWORD, {})
    expect(school.rememberSchool).not.toHaveBeenCalled()
  })
})
