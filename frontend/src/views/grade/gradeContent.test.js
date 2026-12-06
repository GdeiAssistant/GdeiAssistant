import { describe, expect, it } from 'vitest'
import {
  computeTermGradeSummary,
  createGradeActionSheetItems,
  createGradeTableHeaders,
  createGradeTermTabs,
  createGradeYearTabs,
  formatGradeGpa
} from './gradeContent'

describe('grade localized content', () => {
  const messages = {
    'gradePage.year.freshman': 'Year 1',
    'gradePage.year.sophomore': 'Year 2',
    'gradePage.year.junior': 'Year 3',
    'gradePage.year.senior': 'Year 4',
    'gradePage.term.first': 'First Term',
    'gradePage.term.second': 'Second Term',
    'gradePage.table.course': 'Course',
    'gradePage.table.credit': 'Credits',
    'gradePage.table.score': 'Score',
    'gradePage.actionSheet.manageCache': 'Manage Cache Settings',
    'gradePage.actionSheet.updateCache': 'Refresh Cached Data',
    'gradePage.actionSheet.cancel': 'Cancel'
  }

  const t = (key) => messages[key] ?? key

  it('builds localized year tabs', () => {
    expect(createGradeYearTabs(t)).toEqual([
      { value: 0, label: 'Year 1' },
      { value: 1, label: 'Year 2' },
      { value: 2, label: 'Year 3' },
      { value: 3, label: 'Year 4' }
    ])
  })

  it('builds localized term tabs', () => {
    expect(createGradeTermTabs(t)).toEqual([
      { value: 'first', label: 'First Term' },
      { value: 'second', label: 'Second Term' }
    ])
  })

  it('builds localized table headers', () => {
    expect(createGradeTableHeaders(t)).toEqual({
      course: 'Course',
      credit: 'Credits',
      score: 'Score'
    })
  })

  it('builds localized action sheet labels', () => {
    expect(createGradeActionSheetItems(t)).toEqual({
      manageCache: 'Manage Cache Settings',
      updateCache: 'Refresh Cached Data',
      cancel: 'Cancel'
    })
  })

  it('computes term course count, total credits, and formatted GPA', () => {
    expect(
      computeTermGradeSummary('3.72', [
        { gradeName: 'Math', gradeCredit: '4', gradeScore: '92' },
        { gradeName: 'CS', gradeCredit: 3, gradeScore: '95' },
        { gradeName: 'English', gradeCredit: '2.5', gradeScore: '88' }
      ])
    ).toEqual({
      gpaDisplay: '3.72',
      courseCount: 3,
      totalCredits: 9.5,
      totalCreditsDisplay: '9.5'
    })

    expect(
      computeTermGradeSummary(3.5, [
        { gradeName: 'Lab A', gradeCredit: '0.1' },
        { gradeName: 'Lab B', gradeCredit: '0.2' },
        { gradeName: 'Seminar', gradeCredit: '' }
      ])
    ).toEqual({
      gpaDisplay: '3.50',
      courseCount: 3,
      totalCredits: 0.3,
      totalCreditsDisplay: '0.3'
    })
  })

  it('falls back cleanly when GPA is null or grade list is empty', () => {
    expect(formatGradeGpa(null)).toBe('—')
    expect(formatGradeGpa(undefined)).toBe('—')
    expect(formatGradeGpa('')).toBe('—')
    expect(formatGradeGpa(0)).toBe('0.00')

    expect(
      computeTermGradeSummary(null, [
        { gradeName: 'Internship', gradeCredit: '6', gradeScore: '优' },
        { gradeName: 'Practice', gradeCredit: '2', gradeScore: '良' }
      ])
    ).toEqual({
      gpaDisplay: '—',
      courseCount: 2,
      totalCredits: 8,
      totalCreditsDisplay: '8'
    })

    expect(computeTermGradeSummary(null, null)).toEqual({
      gpaDisplay: '—',
      courseCount: 0,
      totalCredits: 0,
      totalCreditsDisplay: '0'
    })
  })
})
