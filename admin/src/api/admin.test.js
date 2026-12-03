import test from 'node:test'
import assert from 'node:assert/strict'

const store = new Map()
globalThis.localStorage = {
  getItem: (k) => (store.has(k) ? store.get(k) : null),
  setItem: (k, v) => { store.set(k, String(v)) },
  removeItem: (k) => { store.delete(k) },
  clear: () => { store.clear() }
}

let replacedUrl = null
globalThis.window = {
  location: {
    pathname: '/',
    replace: (url) => { replacedUrl = url }
  }
}

const {
  http,
  getAdminToken,
  setAdminToken,
  clearAdminToken,
  isTemporaryError,
  classifyAdminError,
  ADMIN_ERROR_KEEP_SESSION,
  ADMIN_ERROR_SIGN_OUT,
  fetchAdminMe,
  loginAdmin,
  fetchReportList,
  fetchFeedbackList
} = await import('./admin.js')

test('admin token helpers store, read, and clear token', () => {
  localStorage.clear()
  assert.equal(getAdminToken(), '')
  setAdminToken('jwt-abc')
  assert.equal(getAdminToken(), 'jwt-abc')
  clearAdminToken()
  assert.equal(getAdminToken(), '')
})

test('request interceptor attaches Bearer token and response interceptor rejects business failure', async () => {
  localStorage.clear()
  setAdminToken('secret-token')
  let capturedHeaders = null
  http.defaults.adapter = async (config) => {
    capturedHeaders = config.headers
    return {
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
      data: { success: false, message: '无权限操作' }
    }
  }
  await assert.rejects(() => fetchFeedbackList('', 0, 20), /无权限操作/)
  assert.equal(capturedHeaders.Authorization, 'Bearer secret-token')
})

test('401 response clears stored token and redirects to /login', async () => {
  localStorage.clear()
  replacedUrl = null
  setAdminToken('expired-token')
  http.defaults.adapter = async (config) => {
    const err = new Error('Request failed with status code 401')
    err.response = { status: 401, data: { message: 'Unauthorized' } }
    err.config = config
    throw err
  }
  await assert.rejects(() => fetchReportList(0, 0, 20), /登录状态已失效/)
  assert.equal(getAdminToken(), '')
  assert.equal(replacedUrl, '/login')
})

test('401 on login preserves backend error message without redirect', async () => {
  localStorage.clear()
  replacedUrl = null
  http.defaults.adapter = async (config) => {
    const err = new Error('Request failed with status code 401')
    err.response = { status: 401, data: { message: '账号或密码错误' } }
    err.config = config
    throw err
  }
  await assert.rejects(() => loginAdmin('admin', 'wrong'), /账号或密码错误/)
  assert.equal(replacedUrl, null)
})

test('fetchReportList preserves numeric status 0 and omits empty string status', async () => {
  const seenParams = []
  http.defaults.adapter = async (config) => {
    seenParams.push(config.params)
    return { status: 200, statusText: 'OK', headers: {}, config, data: { success: true, data: [] } }
  }
  await fetchReportList(0, 0, 20)
  await fetchReportList('', 0, 20)
  assert.equal(seenParams[0].status, 0)
  assert.equal(seenParams[1].status, undefined)
})

test('only network and server problems count as temporary', async () => {
  const outcome = async (status, data) => {
    http.defaults.adapter = async (config) => {
      if (status === 200) return { status, statusText: 'OK', headers: {}, config, data }
      const err = new Error('failed')
      if (status) err.response = { status, data }
      err.config = config
      throw err
    }
    return fetchAdminMe().then(() => null, isTemporaryError)
  }
  assert.equal(await outcome(0), true)
  assert.equal(await outcome(503, {}), true)
  assert.equal(await outcome(429, {}), true)
  assert.equal(await outcome(200, { success: false, code: 50001 }), true)
  assert.equal(await outcome(200, { success: false, code: 50301 }), true)
  assert.equal(await outcome(200, { success: false, code: 50002 }), false)
  assert.equal(await outcome(200, { success: false, code: 50003 }), false)
  assert.equal(await outcome(403, {}), false)
  assert.equal(await outcome(200, { success: false, message: '无权限操作' }), false)
})

test('isTemporaryError accepts only explicit recoverable codes among 5xxxx', () => {
  for (const code of [50001, 50301, 50502]) {
    assert.equal(isTemporaryError({ status: 200, code }), true, `code ${code} should be temporary`)
  }
  for (const code of [50002, 50003, 50401, 50501]) {
    assert.equal(isTemporaryError({ status: 200, code }), false, `code ${code} should be permanent`)
  }
  assert.equal(isTemporaryError({ network: true }), true)
  assert.equal(isTemporaryError({ status: 429 }), true)
  assert.equal(isTemporaryError({ status: 503 }), true)
  assert.equal(isTemporaryError(new TypeError('x is not a function')), false)
  assert.equal(isTemporaryError(null), false)
})

test('admin error classification keeps session only for temporary failures', () => {
  const keepSession = [
    { network: true },
    { status: 503 },
    { status: 429 },
    { status: 200, code: 50301 }
  ]
  const signOut = [
    { status: 401 },
    { status: 403 },
    { status: 200, code: 50003 },
    new TypeError('x is not a function')
  ]

  for (const err of keepSession) {
    assert.equal(classifyAdminError(err), ADMIN_ERROR_KEEP_SESSION)
  }
  for (const err of signOut) {
    assert.equal(classifyAdminError(err), ADMIN_ERROR_SIGN_OUT)
  }
})
