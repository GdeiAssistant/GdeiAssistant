import test from 'node:test'
import assert from 'node:assert/strict'
import {
  ADMIN_THEME_KEY,
  applyAdminTheme,
  clearLegacyAdminAccent,
  initAdminTheme,
  readAdminTheme,
  toggleAdminTheme
} from './theme.js'

function createMemoryStorage(initial = {}) {
  const map = new Map(Object.entries(initial))
  return {
    getItem: (k) => (map.has(k) ? map.get(k) : null),
    setItem: (k, v) => { map.set(k, String(v)) },
    removeItem: (k) => { map.delete(k) }
  }
}

function createFakeRoot(initial = {}) {
  const attrs = new Map(Object.entries(initial))
  return {
    getAttribute: (name) => (attrs.has(name) ? attrs.get(name) : null),
    setAttribute: (name, value) => { attrs.set(name, String(value)) },
    removeAttribute: (name) => { attrs.delete(name) },
    hasAttribute: (name) => attrs.has(name)
  }
}

test('initAdminTheme removes legacy gdei_admin_accent and data-accent while applying stored theme', () => {
  const storage = createMemoryStorage({
    [ADMIN_THEME_KEY]: 'dark',
    gdei_admin_accent: 'kapok'
  })
  const root = createFakeRoot({ 'data-accent': 'kapok' })

  const active = initAdminTheme(storage, root)

  assert.equal(active, 'dark')
  assert.equal(storage.getItem('gdei_admin_accent'), null)
  assert.equal(storage.getItem(ADMIN_THEME_KEY), 'dark')
  assert.equal(root.getAttribute('data-theme'), 'dark')
  assert.equal(root.hasAttribute('data-accent'), false)
})

test('initAdminTheme ignores an invalid stored theme and follows a light system setting', () => {
  const storage = createMemoryStorage({
    [ADMIN_THEME_KEY]: 'sepia',
    gdei_admin_accent: 'haizhu'
  })
  const root = createFakeRoot({ 'data-accent': 'haizhu' })

  const active = initAdminTheme(storage, root, () => ({ matches: false }))

  assert.equal(active, 'light')
  assert.equal(storage.getItem('gdei_admin_accent'), null)
  assert.equal(root.getAttribute('data-theme'), 'light')
  assert.equal(root.hasAttribute('data-accent'), false)
})

test('toggleAdminTheme switches between light and dark without setting data-accent', () => {
  const storage = createMemoryStorage()
  const root = createFakeRoot({ 'data-accent': 'bauhinia' })

  const nextDark = toggleAdminTheme('light', storage, root)
  assert.equal(nextDark, 'dark')
  assert.equal(storage.getItem(ADMIN_THEME_KEY), 'dark')
  assert.equal(root.getAttribute('data-theme'), 'dark')
  assert.equal(root.hasAttribute('data-accent'), false)

  const nextLight = toggleAdminTheme(nextDark, storage, root)
  assert.equal(nextLight, 'light')
  assert.equal(storage.getItem(ADMIN_THEME_KEY), 'light')
  assert.equal(root.getAttribute('data-theme'), 'light')
  assert.equal(root.hasAttribute('data-accent'), false)
})

test('clearLegacyAdminAccent preserves theme preference and tolerates storage errors', () => {
  const storage = createMemoryStorage({
    [ADMIN_THEME_KEY]: 'dark',
    gdei_admin_accent: 'banyan'
  })
  const root = createFakeRoot({
    'data-theme': 'dark',
    'data-accent': 'banyan'
  })

  clearLegacyAdminAccent(storage, root)

  assert.equal(storage.getItem('gdei_admin_accent'), null)
  assert.equal(storage.getItem(ADMIN_THEME_KEY), 'dark')
  assert.equal(root.getAttribute('data-theme'), 'dark')
  assert.equal(root.hasAttribute('data-accent'), false)

  const throwingStorage = {
    getItem() { throw new Error('blocked') },
    setItem() { throw new Error('blocked') },
    removeItem() { throw new Error('blocked') }
  }
  const root2 = createFakeRoot({ 'data-accent': 'kapok' })
  assert.doesNotThrow(() => clearLegacyAdminAccent(throwingStorage, root2))
  assert.equal(root2.hasAttribute('data-accent'), false)
  assert.equal(readAdminTheme(throwingStorage, () => ({ matches: false })), 'light')
  assert.equal(applyAdminTheme('invalid', root2), 'light')
  assert.equal(root2.getAttribute('data-theme'), 'light')
})

test('readAdminTheme follows the system setting only when nothing valid is saved', () => {
  const dark = () => ({ matches: true })
  const light = () => ({ matches: false })
  assert.equal(readAdminTheme(createMemoryStorage(), dark), 'dark')
  assert.equal(readAdminTheme(createMemoryStorage(), light), 'light')
  assert.equal(readAdminTheme(createMemoryStorage({ [ADMIN_THEME_KEY]: 'bogus' }), dark), 'dark')
  assert.equal(readAdminTheme(createMemoryStorage({ [ADMIN_THEME_KEY]: 'light' }), dark), 'light')
  assert.equal(readAdminTheme(createMemoryStorage({ [ADMIN_THEME_KEY]: 'dark' }), light), 'dark')
})

test('clearLegacyAdminAccent and readAdminTheme survive a blocked localStorage getter', () => {
  const descriptor = Object.getOwnPropertyDescriptor(globalThis, 'localStorage')
  Object.defineProperty(globalThis, 'localStorage', {
    configurable: true,
    get() { throw new Error('SecurityError') }
  })
  try {
    const root = createFakeRoot({ 'data-accent': 'kapok' })
    assert.doesNotThrow(() => clearLegacyAdminAccent(undefined, root))
    assert.equal(root.hasAttribute('data-accent'), false)
    assert.equal(readAdminTheme(undefined, () => ({ matches: true })), 'dark')
  } finally {
    if (descriptor) Object.defineProperty(globalThis, 'localStorage', descriptor)
    else delete globalThis.localStorage
  }
})

test('the default media query keeps matchMedia bound to the global object', () => {
  const had = Object.prototype.hasOwnProperty.call(globalThis, 'matchMedia')
  const original = globalThis.matchMedia
  globalThis.matchMedia = function (query) {
    if (this !== globalThis) throw new TypeError('Illegal invocation')
    return { matches: query === '(prefers-color-scheme: dark)' }
  }
  try {
    assert.equal(readAdminTheme(createMemoryStorage()), 'dark')
  } finally {
    if (had) globalThis.matchMedia = original
    else delete globalThis.matchMedia
  }
})
