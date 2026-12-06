export function createGradeYearTabs(t) {
  return [
    { value: 0, label: t('gradePage.year.freshman') },
    { value: 1, label: t('gradePage.year.sophomore') },
    { value: 2, label: t('gradePage.year.junior') },
    { value: 3, label: t('gradePage.year.senior') }
  ]
}

export function createGradeTermTabs(t) {
  return [
    { value: 'first', label: t('gradePage.term.first') },
    { value: 'second', label: t('gradePage.term.second') }
  ]
}

export function formatGradeGpa(gpa) {
  if (gpa == null) return '—'
  const text = String(gpa).trim()
  if (!text) return '—'
  const num = Number(text)
  if (Number.isFinite(num)) {
    return num.toFixed(2)
  }
  return text
}

export function computeTermGradeSummary(gpa, gradeList) {
  const list = Array.isArray(gradeList) ? gradeList : []
  const courseCount = list.length
  const rawCredits = list.reduce((sum, item) => {
    const credit = Number.parseFloat(item?.gradeCredit)
    return Number.isFinite(credit) ? sum + credit : sum
  }, 0)
  const totalCredits = Math.round(rawCredits * 100) / 100

  return {
    gpaDisplay: formatGradeGpa(gpa),
    courseCount,
    totalCredits,
    totalCreditsDisplay: String(totalCredits)
  }
}

export function createGradeTableHeaders(t) {
  return {
    course: t('gradePage.table.course'),
    credit: t('gradePage.table.credit'),
    score: t('gradePage.table.score')
  }
}

export function createGradeActionSheetItems(t) {
  return {
    manageCache: t('gradePage.actionSheet.manageCache'),
    updateCache: t('gradePage.actionSheet.updateCache'),
    cancel: t('gradePage.actionSheet.cancel')
  }
}
