import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ref } from 'vue'

const mocks = vi.hoisted(() => ({
  getSchools: vi.fn(),
  login: vi.fn(),
  routerPush: vi.fn(),
  toastError: vi.fn(),
  toastLoading: vi.fn(),
  toastHideLoading: vi.fn()
}))

vi.mock('vue-router', () => ({
  RouterLink: RouterLinkStub,
  useRoute: () => ({ query: {} }),
  useRouter: () => ({ push: mocks.routerPush })
}))

vi.mock('vue-i18n', () => ({
  useI18n: () => ({
    t: (key, params) => (params ? `${key}:${JSON.stringify(params)}` : key),
    locale: ref('en')
  })
}))

vi.mock('@/api/school.js', () => ({
  getSchools: mocks.getSchools,
  SCHOOL_NOT_AVAILABLE: 'SCHOOL_NOT_AVAILABLE'
}))
vi.mock('@/api/user.js', () => ({ login: mocks.login }))
vi.mock('@/composables/useToast', () => ({
  useToast: () => ({ error: mocks.toastError, loading: mocks.toastLoading, hideLoading: mocks.toastHideLoading })
}))
vi.mock('@/composables/useSocialRealtime.js', () => ({ resetSocialRealtimeOnAuthChange: vi.fn() }))
vi.mock('@/i18n', () => ({ setLocale: vi.fn() }))

import LoginView from './Login.vue'
import { REMEMBERED_SCHOOL_KEY } from '@/composables/useSchoolPicker.js'

const gdei = { id: 'gdei', name: 'Default School', capabilities: ['academic'], isDefault: true }
const example = { id: 'example', name: 'Example University', capabilities: [], isDefault: false }

async function mountLogin() {
  const wrapper = mount(LoginView, {
    attachTo: document.body,
    global: { stubs: { RouterLink: RouterLinkStub, 'router-link': RouterLinkStub } }
  })
  await flushPromises()
  return wrapper
}

async function submit(wrapper) {
  await wrapper.find('input[autocomplete="username"]').setValue('student')
  await wrapper.find('input[autocomplete="current-password"]').setValue('synthetic')
  await wrapper.findAll('.login-consent input')[0].setValue(true)
  await wrapper.find('form').trigger('submit')
  await flushPromises()
}

function sentMetadata() {
  return mocks.login.mock.calls.at(-1)[2]
}

beforeEach(() => {
  for (const fn of Object.values(mocks)) fn.mockReset()
  localStorage.clear()
  localStorage.setItem('gdei_data_source_mode', 'remote')
  mocks.login.mockResolvedValue({ code: 200, data: { token: 'synthetic-token' } })
  document.body.innerHTML = ''
})

describe('Login school picker', () => {
  it('shows no picker and sends no schoolId for a single school', async () => {
    mocks.getSchools.mockResolvedValue({ success: true, data: [gdei] })
    const wrapper = await mountLogin()
    expect(wrapper.find('#login-school').exists()).toBe(false)
    await submit(wrapper)
    expect(sentMetadata()).not.toHaveProperty('schoolId')
  })

  it('hides the demo school so [gdei, demo] behaves like a single school', async () => {
    mocks.getSchools.mockResolvedValue({ success: true, data: [gdei, { id: 'demo', name: 'Demo', capabilities: [], isDefault: false }] })
    const wrapper = await mountLogin()
    expect(wrapper.find('#login-school').exists()).toBe(false)
    await submit(wrapper)
    expect(sentMetadata()).not.toHaveProperty('schoolId')
  })

  it('keeps the old page when the school list fails to load', async () => {
    mocks.getSchools.mockRejectedValue(new Error('offline'))
    const wrapper = await mountLogin()
    expect(wrapper.find('#login-school').exists()).toBe(false)
    await submit(wrapper)
    expect(mocks.login).toHaveBeenCalledTimes(1)
    expect(sentMetadata()).not.toHaveProperty('schoolId')
  })

  it('places a labelled picker before the account field and preselects the default', async () => {
    mocks.getSchools.mockResolvedValue({ success: true, data: [gdei, example] })
    const wrapper = await mountLogin()
    const select = wrapper.find('#login-school')
    expect(select.element.value).toBe('gdei')
    expect(select.element.labels[0].textContent).toBe('loginPage.school.label')
    const fields = [...wrapper.element.querySelectorAll('select, input')].map((el) => el.id || el.getAttribute('autocomplete'))
    expect(fields.indexOf('login-school')).toBeLessThan(fields.indexOf('username'))
    expect(wrapper.text()).not.toContain('loginPage.school.experimental')
  })

  it('omits schoolId for the default school and clears any remembered school', async () => {
    localStorage.setItem(REMEMBERED_SCHOOL_KEY, 'stale')
    mocks.getSchools.mockResolvedValue({ success: true, data: [gdei, example] })
    const wrapper = await mountLogin()
    await submit(wrapper)
    expect(Object.keys(sentMetadata())).toEqual(['campusCredentialConsent', 'consentScene', 'policyDate', 'effectiveDate'])
    expect(localStorage.getItem(REMEMBERED_SCHOOL_KEY)).toBeNull()
  })

  it('sends and remembers a non-default school and shows the experimental note', async () => {
    mocks.getSchools.mockResolvedValue({ success: true, data: [gdei, example] })
    const wrapper = await mountLogin()
    await wrapper.find('#login-school').setValue('example')
    expect(wrapper.find('#login-school-message').text()).toBe('loginPage.school.signInOnly')
    expect(wrapper.find('#login-school').attributes('aria-describedby')).toBe('login-school-message')
    await submit(wrapper)
    expect(sentMetadata().schoolId).toBe('example')
    expect(localStorage.getItem(REMEMBERED_SCHOOL_KEY)).toBe('example')
    expect(mocks.routerPush).toHaveBeenCalledWith('/home')
  })

  it('does not remember a school when login fails', async () => {
    mocks.getSchools.mockResolvedValue({ success: true, data: [gdei, example] })
    mocks.login.mockResolvedValue({ code: 401, message: 'nope' })
    const wrapper = await mountLogin()
    await wrapper.find('#login-school').setValue('example')
    await submit(wrapper)
    expect(localStorage.getItem(REMEMBERED_SCHOOL_KEY)).toBeNull()
  })

  it('handles SCHOOL_NOT_AVAILABLE inline and refreshes the list once', async () => {
    mocks.getSchools
      .mockResolvedValueOnce({ success: true, data: [gdei, example, { id: 'retired', name: 'Retired College', capabilities: [], isDefault: false }] })
      .mockResolvedValueOnce({ success: true, data: [gdei, example] })
    mocks.login.mockRejectedValue(Object.assign(new Error('unavailable'), { errorCode: 'SCHOOL_NOT_AVAILABLE' }))
    const wrapper = await mountLogin()
    await wrapper.find('#login-school').setValue('retired')
    await submit(wrapper)
    expect(mocks.getSchools).toHaveBeenCalledTimes(2)
    expect(wrapper.find('#login-school-message').text()).toBe('loginPage.school.unavailableNamed:{"school":"Retired College"}')
    expect(wrapper.find('#login-school').element.value).toBe('gdei')
    expect(document.activeElement?.id).toBe('login-school')
    expect(mocks.toastError).not.toHaveBeenCalled()
    await wrapper.find('#login-school').setValue('example')
    expect(wrapper.find('#login-school-message').text()).toBe('loginPage.school.signInOnly')
  })

  it('falls back to a toast for SCHOOL_NOT_AVAILABLE when no picker is shown', async () => {
    mocks.getSchools.mockResolvedValue({ success: true, data: [gdei] })
    mocks.login.mockRejectedValue(Object.assign(new Error('unavailable'), { errorCode: 'SCHOOL_NOT_AVAILABLE' }))
    const wrapper = await mountLogin()
    await submit(wrapper)
    expect(mocks.getSchools).toHaveBeenCalledTimes(2)
    expect(mocks.toastError).toHaveBeenCalledWith('loginPage.school.unavailable')
  })
})
