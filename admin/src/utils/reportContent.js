// 举报工单里的"被举报内容"展示文案。后端只给摘要，不在前端拼装敏感信息。
export const DELETED_TARGET_TEXT = '内容已删除'
export const EMPTY_TARGET_TEXT = '暂无内容摘要'

/** 目标已删除、下架或找不到；未知模块（targetExists 为 null）不算已删除。 */
export function isReportTargetMissing(report) {
  return Boolean(report) && report.targetExists === false
}

/** 列表和详情共用的摘要文案。 */
export function reportContentText(report) {
  if (!report || typeof report !== 'object') return ''
  if (isReportTargetMissing(report)) return DELETED_TARGET_TEXT
  const summary = typeof report.targetSummary === 'string' ? report.targetSummary.trim() : ''
  return summary || EMPTY_TARGET_TEXT
}
