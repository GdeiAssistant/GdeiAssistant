import * as data from './mock-data.js'
import { applyLoginCampusCredentialState } from './campus-credential-handlers.js'

// Default school plus one clearly synthetic school, so the login school picker can be exercised.
export const MOCK_SCHOOLS = [
  { id: 'gdei', name: '广东第二师范学院', capabilities: ['academic', 'card'], isDefault: true, experimental: false },
  { id: 'example', name: 'Example University', capabilities: [], isDefault: false, experimental: true }
]

const DEFAULT_SCHOOL_NAMES = {
  'zh-HK': '廣東第二師範學院',
  'zh-TW': '廣東第二師範學院',
  en: 'Guangdong University of Education',
  ja: '広東第二師範学院',
  ko: 'Guangdong University of Education'
}

export function handleSchools(utils) {
  const [school, ...others] = MOCK_SCHOOLS
  return utils.resolveWithDelay(utils.buildSuccess([{ ...school, name: DEFAULT_SCHOOL_NAMES[utils.locale] || school.name }, ...others]))
}

// Accepts only the synthetic address shown as the field's placeholder.
export function handleSchoolSuggestion(payload, utils) {
  if (!String(payload.url || '').startsWith('https://jw.example.edu.cn/jwglxt')) {
    return utils.rejectWithMessage('暂不支持该教务系统网址', { statusCode: 400, errorCode: 'SCHOOL_URL_UNSUPPORTED' })
  }
  return utils.resolveWithDelay(utils.buildSuccess('ACCEPTED'))
}

export function handleLogin(payload, utils) {
  const username = String(payload.username || '').trim()
  const password = String(payload.password || '').trim()

  if (payload.schoolId !== undefined && !MOCK_SCHOOLS.some((school) => school.id === payload.schoolId)) {
    return utils.rejectWithMessage('所选学校暂不可用', { statusCode: 400, errorCode: 'SCHOOL_NOT_AVAILABLE' })
  }

  if (!username || !password) {
    return utils.rejectWithMessage('校园网账号和密码不能为空')
  }

  if (username !== data.MOCK_ACCOUNT_DATA.username || password !== data.MOCK_ACCOUNT_DATA.password) {
    return utils.rejectWithMessage('账号或密码错误，请检查后重试', { statusCode: 401 })
  }

  const nextState = utils.readState()
  nextState.token = 'mock-session-token'
  nextState.schoolId = payload.schoolId || 'gdei'
  applyLoginCampusCredentialState(nextState, username, payload)
  utils.writeState(nextState)
  return utils.resolveWithDelay(utils.buildSuccess({ token: nextState.token }))
}

export function handlePresignedUrl(query, utils) {
  const fileName = query.fileName || 'upload_' + Date.now() + '.jpg'
  const mockKey = 'mock-uploads/' + Date.now() + '/' + fileName
  return utils.resolveWithDelay(utils.buildSuccess({
    objectKey: mockKey,
    url: 'https://mock-storage.example.com/' + mockKey + '?X-Mock-Signature=mock_token_' + Date.now(),
    token: 'mock_upload_token_' + Date.now()
  }))
}

export function handleLogout(token, utils) {
  if (!token) {
    return Promise.resolve()
  }

  const state = utils.readState()
  if (state.token === token) {
    state.token = ''
    utils.writeState(state)
  }
  return Promise.resolve()
}
