import request from '@/utils/request'

/** 登录时所选学校当前不可用（HTTP 400，errorCode 字段） */
export const SCHOOL_NOT_AVAILABLE = 'SCHOOL_NOT_AVAILABLE'

/** The suggested address is not a supported academic system (HTTP 400). */
export const SCHOOL_URL_UNSUPPORTED = 'SCHOOL_URL_UNSUPPORTED'

/**
 * 获取可登录的学校列表（公开接口，无需登录）
 * GET /api/schools
 * 登录页仅把它当作可选增强：失败时静默回落到默认学校，不弹错误提示。
 * @returns {Promise<{ success, code, data: Array<{ id, name, capabilities: string[], isDefault: boolean, experimental?: boolean }> }>}
 */
export function getSchools() {
  return request.get('/schools', { skipErrorTip: true })
}

/** Whether the backend accepts school suggestions. Public: students of unlisted schools have no account. */
export function getSuggestionsOpen() {
  return request.get('/school-submissions', { skipErrorTip: true })
}

/** Suggest an academic system address. The dialog shows failures next to the field. */
export function suggestSchool(url) {
  return request.post('/school-submissions', { url }, { skipErrorTip: true })
}
