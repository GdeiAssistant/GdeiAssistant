import axios from 'axios'
import router from '../router'
import { showErrorTopTips } from './toast.js'
import i18n from '../i18n'
import { isMockMode } from '../services/data-source.js'
import { resetSocialRealtimeOnAuthChange } from '../composables/useSocialRealtime.js'
import { applyTranslationView, noteTranslatedResponse } from '../composables/useMachineTranslation.js'

const _t = (key) => i18n.global.t(key)

/**
 * Allow localized friendly messages (zh/en/ja/ko etc.), but never leak
 * raw HTTP/status/stack/credential technical errors into the UI.
 * @param {string} [raw]
 * @returns {string}
 */
export function sanitizeMessage(raw) {
  const s = String(raw || '').trim()
  if (!s) return _t('common.saveFailed')

  const lower = s.toLowerCase()
  if (
    /status\s*code|request\s*failed|econnrefused|enetunreach|econnreset|socket hang up|network\s*error|error\s*message|stack\s*trace|axioserror|sqlexception|nullpointer/i.test(lower)
    || /\bat\s+[a-z0-9_$]+(?:\.[a-z0-9_$]+)+\(/i.test(s)
    || /\bat\s+[a-z0-9_$.]+\.(?:java|kt|js|mjs|ts):\d+/i.test(s)
    || /^\d{3}(?:\s+(?:internal server error|bad gateway|service unavailable|gateway timeout))?$/i.test(s)
    || /^(error|exception)\s*:/i.test(s)
    || /[A-Za-z]+(Error|Exception)\b/.test(s)
    || /\bbearer\s+[a-z0-9._\-+=/]+/i.test(s)
    || /\b(api[_-]?key|access[_-]?token|refresh[_-]?token|password|secret)\s*[=:]\s*\S+/i.test(s)
  ) {
    return _t('common.systemBusy')
  }

  return s
}

/**
 * 根据 HTTP 状态码与错误类型，映射为友好的中文错误提示
 * 禁止泄露 500、401 等技术数字，登录接口与业务接口区分明确
 * @param {import('axios').AxiosError} error
 * @param {{ isLoginRequest?: boolean }} [options]
 * @returns {string}
 */
function mapErrorToMessage(error, options = {}) {
  const { isLoginRequest } = options
  const status = error.response?.status
  const hasNoStatus = error.response == null
  const msg = (error.message || '').toLowerCase()

  // 网络层异常：无 status（如服务器断开、Gretty 已断），或明确为 Network Error / timeout
  const isNetworkOrTimeout =
    hasNoStatus ||
    msg.includes('network error') ||
    msg.includes('timeout') ||
    error.code === 'ECONNABORTED'
  if (isNetworkOrTimeout) {
    return _t('common.networkError')
  }

  // 有 status 时按状态码严格区分
  switch (status) {
    case 401:
      return isLoginRequest ? _t('common.wrongCredentials') : _t('common.loginExpired')
    case 403:
      return _t('common.noPermission')
    case 404:
      return _t('common.resourceNotFound')
    case 500:
    case 502:
    case 503:
    case 504:
      return _t('common.systemBusy')
    default:
      return _t('common.networkException')
  }
}

// baseURL 来自环境变量，Vite 下使用 VITE_APP_BASE_API；缺省为 /api
const baseURL = import.meta.env.VITE_APP_BASE_API ?? '/api'
const service = axios.create({
  baseURL,
  timeout: 15000,
  withCredentials: false  // 当前前后端鉴权仅依赖 Authorization Header，不发送 Cookie
})

const LOGIN_PATH = '/login'
const AUTH_EXPIRED_CODE = 400302

/**
 * 统一处理登录失效：展示后端文案、清理本地缓存并跳转登录页
 * @param {string} rawMessage
 */
function handleLogout(rawMessage, config) {
  const token = localStorage.getItem('token')
  const authorization = config?.headers?.get?.('Authorization') ?? config?.headers?.Authorization
  if (!token || authorization !== `Bearer ${token}`) return
  const safeMessage = sanitizeMessage(rawMessage || _t('common.loginExpiredDefault'))
  if (!config?.skipErrorTip) showErrorTopTips(safeMessage)
  try {
    localStorage.removeItem('token')
    resetSocialRealtimeOnAuthChange()
    sessionStorage.clear()
  } catch (_) {}
  const currentPath = router.currentRoute?.value?.fullPath
  if (currentPath && currentPath !== LOGIN_PATH && !currentPath.startsWith(`${LOGIN_PATH}?`)) {
    router.push({ path: LOGIN_PATH, query: { redirect: currentPath } }).catch(() => {})
  } else {
    router.push(LOGIN_PATH).catch(() => {})
  }
}

function entriesToObject(entries) {
  const result = {}
  for (const [key, value] of entries) {
    if (Object.prototype.hasOwnProperty.call(result, key)) {
      if (Array.isArray(result[key])) {
        result[key].push(value)
      } else {
        result[key] = [result[key], value]
      }
    } else {
      result[key] = value
    }
  }
  return result
}

function normalizeMockData(rawData) {
  if (!rawData) return {}
  if (typeof FormData !== 'undefined' && rawData instanceof FormData) {
    return entriesToObject(rawData.entries())
  }
  if (typeof URLSearchParams !== 'undefined' && rawData instanceof URLSearchParams) {
    return entriesToObject(rawData.entries())
  }
  if (typeof rawData === 'string') {
    try {
      return JSON.parse(rawData)
    } catch (_) {
      if (rawData.includes('=')) {
        return entriesToObject(new URLSearchParams(rawData).entries())
      }
      return {}
    }
  }
  return typeof rawData === 'object' ? rawData : {}
}

/**
 * Mock 拦截：mock 模式下不发真实请求，直接返回本地模拟数据。
 * 通过 axios adapter 实现 — 返回一个 Promise 即可跳过真实网络请求。
 */
function createMockAdapter(config) {
  const method = (config.method || 'GET').toUpperCase()
  const path = (config.baseURL || '') + (config.url || '')
  const token = localStorage.getItem('token') || ''

  // GET 请求的 query params 在 config.params 里，合并进 data 供 mock handler 读取
  const params = config.params && typeof config.params === 'object' ? config.params : {}
  const isChatImageFormData = /\/social\/conversations\/[^/]+\/messages\/image$/.test(path)
    && typeof FormData !== 'undefined'
    && config.data instanceof FormData
  const data = isChatImageFormData ? config.data : normalizeMockData(config.data)
  const mergedData = isChatImageFormData
    ? data
    : Object.assign({}, params, data && typeof data === 'object' ? data : {})

  return import('../mock/index.js').then(({ handleRequest }) => handleRequest({
    path,
    method,
    data: mergedData,
    token,
    locale: config.headers?.['Accept-Language']
  })).then((mockData) => ({
    data: mockData,
    status: 200,
    statusText: 'OK (Mock)',
    headers: {},
    config
  })).catch((err) => {
    // Mock handler rejected — wrap as axios-compatible error response
    const status = err.statusCode || 400
    const errorResponse = {
      data: { success: false, code: status, errorCode: err.errorCode, message: err.message || _t('common.saveFailed') },
      status,
      statusText: 'Mock Error',
      headers: {},
      config
    }
    if (status === 401) {
      // Let axios error interceptor handle 401 normally
      const axiosError = new Error(err.message)
      axiosError.response = errorResponse
      axiosError.config = config
      return Promise.reject(axiosError)
    }
    // For other mock errors, resolve with error payload so response interceptor handles it
    return errorResponse
  })
}

/**
 * 后端仅从标准头 Authorization: Bearer <JWT> 读取 Token，请求拦截器只附加该头。
 * Mock 模式下通过 adapter 跳过真实网络请求。
 */
service.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token')
    if (!config.headers) config.headers = {}
    config.headers['X-Client-Type'] = 'WEB'
    applyTranslationView(config, i18n.global.locale.value || 'zh-CN')
    if (token) {
      config.headers['Authorization'] = 'Bearer ' + token
    }
    // Mock 模式：用自定义 adapter 替代真实请求
    if (isMockMode()) {
      config.adapter = createMockAdapter
    }
    return config
  },
  (error) => Promise.reject(error)
)

/**
 * 调用方可通过 config.skipErrorTip 关闭全局提示，或通过 config.quietErrorCodes
 * 仅对指定 errorCode 关闭提示（由页面自行展示更具体的文案）。
 */
function shouldShowErrorTip(config, errorCode) {
  if (config?.skipErrorTip) return false
  const quiet = config?.quietErrorCodes
  return !(errorCode && Array.isArray(quiet) && quiet.includes(errorCode))
}

/** Stable error fields shared by HTTP and business failures. */
function businessError(response, message) {
  const error = new Error(sanitizeMessage(message))
  error.status = response.status
  error.businessCode = response.data?.code
  error.errorCode = response.data?.errorCode
  error.retryable = false
  error.cancelled = false
  error.response = response
  return error
}

// 响应拦截器：统一处理错误并展示提示
service.interceptors.response.use(
  (response) => {
    // 鉴权头像等 blob：直接返回二进制，不做 JSON success 包装解析
    if (response.config?.responseType === 'blob' || response.data instanceof Blob) {
      return response.data
    }
    const res = response.data
    if (res) {
      // 1) 样板间受限：后端约定 code 处于 400300 - 400399 区间
      if (typeof res.code === 'number' && res.code >= 400300 && res.code < 400400) {
        // 400302：无效令牌 -> 自动登出并回到登录页（文案由后端驱动）
        if (res.code === AUTH_EXPIRED_CODE) {
          handleLogout(res.message || _t('common.invalidToken'), response.config)
          return Promise.reject(businessError(response, res.message))
        }
        const safeMessage = sanitizeMessage(res.message)
        if (!response.config?.skipErrorTip) {
          showErrorTopTips(safeMessage)
        }
        return Promise.reject(businessError(response, safeMessage))
      }
      // 2) 通用业务失败
      if (res.success === false) {
        const safeMessage = sanitizeMessage(res.message)
        if (shouldShowErrorTip(response.config, res.errorCode)) {
          showErrorTopTips(safeMessage)
        }
        const err = businessError(response, safeMessage)
        return Promise.reject(err)
      }
    }
    noteTranslatedResponse(response)
    return res
  },
  (error) => {
    if (error.code === 'ERR_CANCELED' || error.name === 'CanceledError') { error.cancelled = true; error.retryable = false; return Promise.reject(error) }
    error.cancelled = false
    error.status = error.response?.status
    error.errorCode = error.response?.data?.errorCode
    error.businessCode = error.response?.data?.code
    error.retryable = !error.response || error.status === 429 || error.status >= 500
    const status = error.response?.status
    const isLoginRequest = error.config?.url?.includes('/auth/login')

    // 401：登录状态失效，清空本地缓存并跳转登录页
    if (status === 401) {
      if (!isLoginRequest) {
        const backendMsg = error.response?.data?.message
        handleLogout(backendMsg || _t('common.loginExpiredDefault'), error.config)
      }
      return Promise.reject(error)
    }

    // 404：接口不存在
    if (status === 404) {
      const notFoundMsg = _t('common.apiNotFound')
      error.message = notFoundMsg
      if (!error.config?.skipErrorTip) showErrorTopTips(notFoundMsg)
      return Promise.reject(error)
    }

    // 500：服务器错误
    if (status === 500) {
      const serverErrMsg = _t('common.serverError')
      error.message = serverErrMsg
      if (!error.config?.skipErrorTip) showErrorTopTips(serverErrMsg)
      return Promise.reject(error)
    }

    // 其他 HTTP / 网络错误：400 优先透出净化后的业务校验原因
    const backendMessage = status === 400 ? sanitizeMessage(error.response?.data?.message) : ''
    const friendlyMessage = backendMessage || mapErrorToMessage(error, { isLoginRequest })
    error.message = friendlyMessage
    try {
      if (shouldShowErrorTip(error.config, error.errorCode)) showErrorTopTips(friendlyMessage)
    } catch (_) {}

    return Promise.reject(error)
  }
)

export default service
