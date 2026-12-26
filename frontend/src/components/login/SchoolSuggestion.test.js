import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({ open: vi.fn(), suggest: vi.fn(), success: vi.fn() }))

vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))
vi.mock('@/api/school.js', () => ({
  getSuggestionsOpen: mocks.open,
  suggestSchool: mocks.suggest,
  SCHOOL_URL_UNSUPPORTED: 'SCHOOL_URL_UNSUPPORTED'
}))
vi.mock('@/composables/useToast', () => ({ useToast: () => ({ success: mocks.success }) }))

import SchoolSuggestion from './SchoolSuggestion.vue'

const AppDialog = {
  props: ['open'],
  emits: ['close', 'confirm'],
  template: '<div v-if="open"><slot /><button class="confirm" @click="$emit(\'confirm\')" /></div>'
}

async function render() {
  const wrapper = mount(SchoolSuggestion, { global: { stubs: { AppDialog } } })
  await flushPromises()
  return wrapper
}

async function send(wrapper, url) {
  await wrapper.find('.school-suggestion').trigger('click')
  await wrapper.find('input').setValue(url)
  await wrapper.find('form').trigger('submit')
  await flushPromises()
}

beforeEach(() => {
  for (const fn of Object.values(mocks)) fn.mockReset()
  mocks.open.mockResolvedValue({ data: true })
})

describe('SchoolSuggestion.vue', () => {
  it('stays hidden while the backend is closed or too old', async () => {
    mocks.open.mockResolvedValueOnce({ data: false }).mockRejectedValueOnce({ status: 404 })
    expect((await render()).find('button').exists()).toBe(false)
    expect((await render()).find('button').exists()).toBe(false)
  })

  it.each([
    ['ACCEPTED', 'loginPage.suggest.accepted', undefined],
    ['ALREADY_AVAILABLE', 'loginPage.suggest.available', [[]]]
  ])('sends the trimmed address and closes on %s', async (data, message, emitted) => {
    mocks.suggest.mockResolvedValue({ data })
    const wrapper = await render()
    await send(wrapper, '  https://jw.example.edu.cn/jwglxt ')
    expect(mocks.suggest).toHaveBeenCalledWith('https://jw.example.edu.cn/jwglxt')
    expect(mocks.success).toHaveBeenCalledWith(message)
    expect(wrapper.emitted('available')).toEqual(emitted)
    expect(wrapper.find('input').exists()).toBe(false)
  })

  it.each([
    [{ errorCode: 'SCHOOL_URL_UNSUPPORTED', status: 400, message: 'x' }, 'loginPage.suggest.unsupported'],
    [{ status: 429, message: 'x' }, 'loginPage.suggest.limited'],
    [{ status: 503, message: 'busy' }, 'busy']
  ])('keeps the address and explains %j', async (failure, message) => {
    mocks.suggest.mockRejectedValue(failure)
    const wrapper = await render()
    await send(wrapper, 'https://other.example')
    expect(wrapper.find('[role="alert"]').text()).toBe(message)
    expect(wrapper.find('input').element.value).toBe('https://other.example')
    expect(mocks.success).not.toHaveBeenCalled()
  })

  it('asks for an address before sending', async () => {
    const wrapper = await render()
    await send(wrapper, '   ')
    expect(wrapper.find('[role="alert"]').text()).toBe('loginPage.suggest.required')
    expect(mocks.suggest).not.toHaveBeenCalled()
  })
})
