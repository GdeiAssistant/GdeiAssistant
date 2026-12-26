import test from 'node:test'
import assert from 'node:assert/strict'
import { actionLabel, auditNote, moduleLabel, reportReasonLabel, roleLabel, sanctionLabel } from './labels.js'

test('known codes get a Chinese name and unknown codes stay visible', () => {
  assert.equal(sanctionLabel('MUTE'), '禁言')
  assert.equal(actionLabel('HANDLE_REPORT'), '处理举报')
  assert.equal(moduleLabel('user_role'), '管理员角色')
  assert.equal(roleLabel('SUPER_ADMIN'), '超级管理员')
  assert.equal(reportReasonLabel('fraud'), '欺诈或虚假信息')
  assert.equal(reportReasonLabel('旧的自由文字'), '旧的自由文字')
  assert.equal(actionLabel('NEW_ACTION'), 'NEW_ACTION')
  assert.equal(moduleLabel('constructor'), 'constructor')
  assert.equal(moduleLabel(undefined), '')
})

test('audit notes translate codes but keep text written by an administrator', () => {
  assert.equal(auditNote({ action: 'GRANT_ROLE', reason: 'OPERATOR' }), '运营')
  assert.equal(auditNote({ action: 'REPLY_FEEDBACK', reason: 'RESOLVED' }), '已解决')
  assert.equal(auditNote({ action: 'SANCTION_USER_BAN', reason: 'RESOLVED' }), 'RESOLVED')
  assert.equal(auditNote({ action: 'HANDLE_REPORT' }), '')
})
