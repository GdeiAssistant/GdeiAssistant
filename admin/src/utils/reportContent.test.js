import test from 'node:test'
import assert from 'node:assert/strict'
import {
  DELETED_TARGET_TEXT,
  EMPTY_TARGET_TEXT,
  isReportTargetMissing,
  reportContentText
} from './reportContent.js'

test('existing targets show the backend summary', () => {
  assert.equal(reportContentText({ targetExists: true, targetSummary: ' 第一条举报内容 ' }), '第一条举报内容')
  assert.equal(reportContentText({ targetExists: true, targetSummary: '' }), EMPTY_TARGET_TEXT)
  assert.equal(reportContentText({ targetExists: true }), EMPTY_TARGET_TEXT)
})

test('deleted or taken-down targets show 内容已删除 instead of an empty row', () => {
  assert.equal(reportContentText({ targetExists: false, targetSummary: '不应展示' }), DELETED_TARGET_TEXT)
  assert.equal(reportContentText({ targetExists: false }), DELETED_TARGET_TEXT)
  assert.equal(isReportTargetMissing({ targetExists: false }), true)
})

test('unknown modules and missing reports do not claim the target was deleted', () => {
  assert.equal(reportContentText({ targetExists: null, targetSummary: '旧数据仍可读' }), '旧数据仍可读')
  assert.equal(reportContentText({ targetExists: undefined, targetSummary: '旧数据仍可读' }), '旧数据仍可读')
  assert.equal(isReportTargetMissing({ targetExists: null }), false)
  assert.equal(isReportTargetMissing(null), false)
  assert.equal(reportContentText(null), '')
  assert.equal(reportContentText('not-a-report'), '')
})
