import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick } from 'vue'
import Grade from './Grade.vue'

const mocks = vi.hoisted(() => ({
  getGrade: vi.fn(), updateGradeCache: vi.fn(),
  getSchedule: vi.fn(), updateScheduleCache: vi.fn(), addCustomSchedule: vi.fn(), deleteCustomSchedule: vi.fn(),
  success: vi.fn(), error: vi.fn(), loading: vi.fn(), hideLoading: vi.fn(), back: vi.fn(), push: vi.fn()
}))
vi.mock('@/api/grade', () => ({ getGrade: mocks.getGrade, updateGradeCache: mocks.updateGradeCache }))
vi.mock('@/api/schedule', () => ({ getSchedule: mocks.getSchedule, updateScheduleCache: mocks.updateScheduleCache,
  addCustomSchedule: mocks.addCustomSchedule, deleteCustomSchedule: mocks.deleteCustomSchedule }))
vi.mock('@/composables/useToast', () => ({ useToast: () => mocks }))
vi.mock('vue-router', () => ({ useRouter: () => mocks }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key, params) => params?.count != null ? `${key}:${params.credits}/${params.count}` : key }) }))

let app, root, listeners
const flush = async () => { for (let i = 0; i < 4; i++) await Promise.resolve(); await nextTick() }
const mount = async () => {
  root = document.createElement('div'); document.body.append(root)
  app = createApp(Grade); app.mount(root); await flush()
}
const click = async label => {
  const button = [...document.querySelectorAll('button')].find(item => item.textContent.trim() === label)
  expect(button, `button ${label}`).toBeTruthy(); button.click(); await flush()
}
const setDesktop = matches => {
  listeners = []
  window.matchMedia = vi.fn(() => ({
    matches,
    addEventListener: (_, fn) => listeners.push(fn),
    removeEventListener: () => {}
  }))
}
const data = { success: true, data: {
  firstTermGPA: 3.72, secondTermGPA: null,
  firstTermGradeList: [
    { gradeName: '高等数学', gradeCredit: 4, gradeScore: '92', gradeType: '必修' },
    { gradeName: '大学英语', gradeCredit: 3, gradeScore: '88' }
  ],
  secondTermGradeList: []
} }

beforeEach(() => { Object.values(mocks).forEach(mock => mock.mockReset?.()) })
afterEach(() => { app?.unmount(); app = null; document.body.replaceChildren(); delete window.matchMedia })

describe('grade page desktop layout', () => {
  it('shows the selected term summary beside its table and switches terms', async () => {
    setDesktop(true)
    mocks.getGrade.mockResolvedValue(data)
    await mount()
    const summary = root.querySelector('.grade-summary-card')
    expect(summary).toBeTruthy()
    expect(summary.textContent).toContain('3.72')
    expect(summary.textContent).toContain('gradePage.summary.stats:7/2')
    expect(root.textContent).toContain('高等数学')
    expect(root.textContent).toContain('必修')

    const secondTab = root.querySelectorAll('.grade-term-switch__item')[1]
    secondTab.click(); await flush()
    expect(root.querySelector('.grade-summary-card').textContent).toContain('—')
    expect(root.textContent).toContain('gradePage.empty')
    expect(root.textContent).not.toContain('高等数学')
  })

  it('shows the desktop skeleton while loading and the error state on failure', async () => {
    setDesktop(true)
    let reject
    mocks.getGrade.mockReturnValue(new Promise((_, no) => { reject = no }))
    await mount()
    expect(root.querySelector('.grade-desktop-layout')).toBeTruthy()
    expect(root.querySelector('.grade-summary-card__gpa')).toBeFalsy()
    reject(new Error('synthetic outage')); await flush()
    expect(root.querySelector('.grade-desktop-layout')).toBeFalsy()
  })

  it('uses the phone layout below the breakpoint and follows viewport changes', async () => {
    setDesktop(false)
    mocks.getGrade.mockResolvedValue(data)
    await mount()
    expect(root.querySelector('.grade-summary-card')).toBeFalsy()
    expect(root.textContent).toContain('gradePage.term.first')
    listeners.forEach(fn => fn({ matches: true })); await flush()
    expect(root.querySelector('.grade-summary-card')).toBeTruthy()
  })
})
