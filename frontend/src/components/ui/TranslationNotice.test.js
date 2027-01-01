import { mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it } from 'vitest'
import i18n, { setLocale } from '@/i18n'
import service from '@/utils/request'
import { resetTranslationView, useKeptSelection, useMachineTranslation } from '@/composables/useMachineTranslation'
import TranslationNotice from './TranslationNotice.vue'

const load = (sent, headers = { 'x-machine-translated': 'true' }, method = 'get', options = {}) =>
  service.request({ url: '/topic/1', method, ...options, adapter: async (config) => {
    sent.push(config.headers['Accept-Language'])
    return { data: { success: true }, status: 200, headers, config }
  } })
const mountNotice = () => mount(TranslationNotice, { global: { plugins: [i18n] } })

describe('machine translation notice', () => {
  beforeEach(async () => {
    await setLocale('en')
    resetTranslationView()
  })

  it('appears only when a response was machine translated, and not on the next page', async () => {
    const notice = mountNotice()
    await load([], {})
    expect(notice.text()).toBe('')
    await load([])
    expect(notice.text()).toContain('Machine translation')
    resetTranslationView()
    await notice.vm.$nextTick()
    expect(notice.text()).toBe('')
  })

  it('loads the page again in the original and back in the translation', async () => {
    const sent = []
    const { reloadKey } = useMachineTranslation()
    const before = reloadKey.value
    const notice = mountNotice()
    await load(sent)
    await notice.get('button').trigger('click')
    expect(reloadKey.value).toBe(before + 1)
    expect(notice.text()).toContain('Showing the original')
    await load(sent, {})
    await load(sent, {}, 'post')
    await load(sent, {}, 'post', { readsContent: true })
    await notice.get('button').trigger('click')
    await load(sent)
    expect(sent).toEqual(['en', 'zh-CN', 'en', 'zh-CN', 'en'])
    expect(notice.text()).toContain('Machine translation')
  })

  it('keeps the selected tab when the page loads again, but not for the next page', () => {
    const { toggleOriginal } = useMachineTranslation()
    useKeptSelection('news.type', 1).value = 3
    toggleOriginal()
    expect(useKeptSelection('news.type', 1).value).toBe(3)
    expect(useKeptSelection('news.type', 1).value).toBe(1)
    useKeptSelection('news.type', 1).value = 3
    toggleOriginal()
    resetTranslationView()
    expect(useKeptSelection('news.type', 1).value).toBe(1)
  })

  it('ignores an answer that arrives after the page was left', async () => {
    let answer
    const notice = mountNotice()
    const pending = service.get('/topic/1', {
      adapter: (config) => new Promise((resolve) => {
        answer = () => resolve({ data: { success: true }, status: 200, headers: { 'x-machine-translated': 'true' }, config })
      })
    })
    await expect.poll(() => typeof answer).toBe('function')
    resetTranslationView()
    answer()
    await pending
    expect(notice.text()).toBe('')
  })
})
