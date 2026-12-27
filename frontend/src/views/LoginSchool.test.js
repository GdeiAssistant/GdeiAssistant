import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ref } from 'vue'

const mocks = vi.hoisted(() => ({
  getSchools: vi.fn(),
  suggestionsOpen: vi.fn(),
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
  getSuggestionsOpen: mocks.suggestionsOpen,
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
const example = { id: 'example', name: 'Example University', capabilities: [], isDefault: false, experimental: true }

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

  it('still offers the suggestion entry when only the default school is available', async () => {
    mocks.suggestionsOpen.mockResolvedValue({ data: true })
    mocks.getSchools.mockResolvedValue({ success: true, data: [gdei] })
    const wrapper = await mountLogin()
    expect(wrapper.find('#login-school').exists()).toBe(false)
    expect(wrapper.findAll('.school-suggestion')).toHaveLength(1)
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
    expect(select.findAll('option').map((option) => option.text())).toEqual([
      'Default School', 'Example University · loginPage.school.experimentalTag'
    ])
    expect(wrapper.find('#login-school-message').exists()).toBe(false)
  })

  it('reloads translated names after a language change and keeps the selection', async () => {
    mocks.getSchools
      .mockResolvedValueOnce({ success: true, data: [gdei, example] })
      .mockResolvedValueOnce({ success: true, data: [gdei, { ...example, name: 'Translated University' }] })
    const wrapper = await mountLogin()
    await wrapper.find('#login-school').setValue('example')
    await wrapper.find('.login-locale select').setValue('ja')
    await flushPromises()
    expect(wrapper.find('option[value="example"]').text()).toContain('Translated University')
    expect(wrapper.find('#login-school').element.value).toBe('example')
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
    expect(wrapper.text()).not.toContain('loginPage.school.importHint')
  })

  it.each([
    { status: 500, businessCode: 50001 }, // Adapter, unsupported captcha and upstream errors share this response.
    { status: 502 },
    { status: 503 },
    { status: 504 },
    { status: 200, businessCode: 50301 },
    { code: 'ECONNABORTED' },
    { code: 'ETIMEDOUT' }
  ])('offers offline timetable import for an experimental school on %j', async (failure) => {
    mocks.getSchools.mockResolvedValue({ data: [gdei, { ...example, capabilities: ['academic'] }] })
    mocks.login.mockRejectedValue(failure)
    const wrapper = await mountLogin()
    const select = wrapper.find('#login-school')
    await select.setValue('example')
    expect(wrapper.find('#login-school-message').text()).toBe('loginPage.school.experimental')
    expect(wrapper.text()).not.toContain('loginPage.school.importHint')
    await submit(wrapper)
    expect(wrapper.find('[role="status"]').text()).toBe('loginPage.school.importHint')
    await select.setValue('gdei')
    await select.setValue('example')
    expect(wrapper.text()).not.toContain('loginPage.school.importHint')
  })

  it.each([
    { status: 401, businessCode: 40017 },
    { status: 429 },
    { errorCode: 'LOGIN_THROTTLED' },
    { status: 409, businessCode: 40901 },
    { status: 400, errorCode: 'SCHOOL_NOT_AVAILABLE' },
    { cancelled: true }
  ])('clears an earlier import hint on retry with %j', async (failure) => {
    mocks.getSchools.mockResolvedValue({ data: [gdei, example] })
    mocks.login.mockResolvedValueOnce({ code: 50001 }).mockRejectedValueOnce(failure)
    const wrapper = await mountLogin()
    await wrapper.find('#login-school').setValue('example')
    await submit(wrapper)
    expect(wrapper.text()).toContain('loginPage.school.importHint')
    await submit(wrapper)
    expect(wrapper.text()).not.toContain('loginPage.school.importHint')
  })

  it('keeps an unflagged non-default school selectable without a tag or import hint', async () => {
    mocks.getSchools.mockResolvedValue({ data: [gdei, { ...example, experimental: false }] })
    mocks.login.mockRejectedValue({ status: 500, businessCode: 50001 })
    const wrapper = await mountLogin()
    await wrapper.find('#login-school').setValue('example')
    expect(wrapper.find('option[value="example"]').text()).toBe('Example University')
    await submit(wrapper)
    expect(sentMetadata().schoolId).toBe('example')
    expect(wrapper.text()).not.toContain('loginPage.school.importHint')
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
