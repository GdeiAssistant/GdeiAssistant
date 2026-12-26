import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({ report: vi.fn(), success: vi.fn() }))

vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))
vi.mock('@/api/moderationEndpoints.js', () => ({ postModerationReport: mocks.report }))
vi.mock('@/composables/useToast', () => ({ useToast: () => ({ success: mocks.success }) }))

import ReportButton from './ReportButton.vue'

const AppDialog = {
  name: 'AppDialog',
  props: ['open', 'title'],
  emits: ['close', 'confirm'],
  template: '<div v-if="open"><h2>{{ title }}</h2><slot /><button class="confirm" @click="$emit(\'confirm\')" /></div>'
}
const render = (props) => mount({ components: { ReportButton }, setup: () => ({ props }), template: '<div><ReportButton v-bind="props" /></div>' }, {
  global: { stubs: { AppDialog } }
})

describe('ReportButton.vue', () => {
  beforeEach(() => vi.clearAllMocks())

  it('sends the chosen reason and closes', async () => {
    mocks.report.mockResolvedValue({ success: true })
    const wrapper = render({ module: 'topic', targetId: 9 })
    await wrapper.find('.report-button').trigger('click')
    await wrapper.find('input[value="fraud"]').setValue()
    await wrapper.find('textarea').setValue('  fake  ')
    await wrapper.find('.confirm').trigger('click')
    await flushPromises()

    expect(mocks.report).toHaveBeenCalledWith({ module: 'topic', targetId: '9', reason: 'fraud', detail: 'fake' })
    expect(mocks.success).toHaveBeenCalledWith('report.success')
    expect(wrapper.find('textarea').exists()).toBe(false)
  })

  it('passes layout classes to the button', () => {
    expect(render({ module: 'social', targetId: 'public-1', class: 'ml-2' }).find('.report-button').classes()).toContain('ml-2')
  })

  it('keeps the form open when sending fails', async () => {
    mocks.report.mockRejectedValue(new Error('offline'))
    const wrapper = render({ module: 'social', targetId: 'public-1' })
    await wrapper.find('.report-button').trigger('click')
    expect(wrapper.text()).toContain('report.titleUser')
    await wrapper.find('textarea').setValue('text')
    await wrapper.find('.confirm').trigger('click')
    await flushPromises()

    expect(mocks.success).not.toHaveBeenCalled()
    expect(wrapper.find('textarea').element.value).toBe('text')
  })
})
