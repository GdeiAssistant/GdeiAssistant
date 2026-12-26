// 后端代码对应的中文名称。未知代码原样显示，避免隐藏新类型。
const ROLES = { SUPER_ADMIN: '超级管理员', MODERATOR: '内容审核', OPERATOR: '运营' }
const SANCTIONS = { BAN: '封禁', MUTE: '禁言' }
const ACTIONS = {
  CREATE_ANNOUNCEMENT: '发布公告',
  REPLY_FEEDBACK: '回复反馈',
  HANDLE_REPORT: '处理举报',
  GRANT_ROLE: '授予角色',
  REVOKE_ROLE: '撤销角色',
  SANCTION_USER_BAN: '封禁账号',
  SANCTION_USER_MUTE: '禁言账号',
  UNSANCTION_USER: '解除处罚'
}
const MODULES = {
  secret: '树洞',
  express: '表白墙',
  marketplace: '二手交易',
  lostandfound: '失物招领',
  topic: '话题',
  photograph: '拍好校园',
  delivery: '快递代取',
  dating: '卖室友',
  social: '社交',
  announcement: '全站公告',
  feedback: '反馈工单',
  moderation: '内容举报',
  user_role: '管理员角色',
  user: '用户治理'
}
const FEEDBACK_STATUS = { PENDING: '待处理', IN_PROGRESS: '处理中', RESOLVED: '已解决', CLOSED: '已关闭' }

const REPORT_REASONS = {
  spam: '广告或刷屏',
  abuse: '辱骂或骚扰',
  sexual: '色情低俗',
  fraud: '欺诈或虚假信息',
  privacy: '泄露隐私',
  other: '其他'
}

const lookup = (map, code) => (Object.hasOwn(map, code) ? map[code] : String(code ?? ''))

export const roleLabel = (code) => lookup(ROLES, code)
export const sanctionLabel = (code) => lookup(SANCTIONS, code)
export const actionLabel = (code) => lookup(ACTIONS, code)
export const moduleLabel = (code) => lookup(MODULES, code)
export const reportReasonLabel = (code) => lookup(REPORT_REASONS, code)

/** 角色操作的备注是角色代码，反馈回复的备注是状态代码，其余是管理员填写的文字。 */
export function auditNote(log) {
  if (!log.reason) return ''
  if (log.action === 'GRANT_ROLE' || log.action === 'REVOKE_ROLE') return roleLabel(log.reason)
  if (log.action === 'REPLY_FEEDBACK') return lookup(FEEDBACK_STATUS, log.reason)
  return log.reason
}
