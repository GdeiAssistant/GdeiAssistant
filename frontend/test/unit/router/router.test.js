import { describe, expect, it, vi } from 'vitest'
import router, {
  AUTH_WHITELIST,
  hasDesktopSidebar,
  hasToken,
  isWhitelisted,
  resolveNavigationTarget,
  resolveScrollPosition,
  shouldUseDesktopShell,
} from '../../../src/router/index.js'

describe('router auth helpers', () => {

  it('reads token state from the provided storage object', () => {
    const storage = {
      getItem: vi.fn().mockReturnValue('jwt-token'),
    }

    expect(hasToken(storage)).toBe(true)
    expect(storage.getItem).toHaveBeenCalledWith('token')
    expect(hasToken({ getItem: () => '' })).toBe(false)
  })

  it('matches whitelisted paths by exact match and nested prefixes', () => {
    expect(AUTH_WHITELIST).toContain('/about')
    expect(isWhitelisted('/about')).toBe(true)
    expect(isWhitelisted('/policy/privacy')).toBe(true)
    expect(isWhitelisted('/secret/home')).toBe(false)
  })

  it('resolves navigation redirects for logged-in and anonymous users', () => {
    expect(resolveNavigationTarget('/', false)).toBe('/login')
    expect(resolveNavigationTarget('/', true)).toBe('/home')
    expect(resolveNavigationTarget('/login', true)).toBe('/home')
    expect(resolveNavigationTarget('/about/account', false)).toBeNull()
    expect(resolveNavigationTarget('/secret/home', false)).toBe('/login')
    expect(resolveNavigationTarget('/secret/home', true)).toBeNull()
  })

  it('resets scroll to the top for normal route changes and preserves browser back positions', () => {
    expect(resolveScrollPosition({}, {}, null)).toEqual({ left: 0, top: 0 })
    expect(resolveScrollPosition({}, {}, { left: 0, top: 420 })).toEqual({ left: 0, top: 420 })
  })
})

describe('router desktop shell decision', () => {
  const standaloneFeaturePaths = [
    '/appearance',
    '/grade',
    '/schedule',
    '/cet',
    '/cet/save',
    '/library',
    '/library/search',
    '/library/list',
    '/library/detail',
    '/library/borrow',
    '/card',
    '/card/records',
    '/card/list',
    '/card/info',
    '/evaluate',
    '/spare',
    '/kaoyan',
    '/kaoyan/result',
    '/pe',
    '/news',
    '/news/id/42',
    '/user/privacy-setting',
    '/user/feature-manage',
    '/user/password',
    '/user/login-record',
    '/user/realname',
    '/user/bind-phone',
    '/user/bind-email',
    '/user/delete',
    '/user/feedback',
    '/user/download',
    '/user/avatar-edit',
    '/data',
    '/data/electricity',
    '/data/yellowpage',
  ]

  const legacyRedirectTargets = [
    ['/collection', '/library'],
    ['/collection/search', '/library/search'],
    ['/collection/list', '/library/list'],
    ['/collection/detail', '/library/detail'],
    ['/book', '/library/borrow'],
    ['/spare/list', '/spare'],
  ]

  const communityPaths = [
    '/marketplace/home',
    '/marketplace/detail/101',
    '/lostandfound/home',
    '/secret/home',
    '/express/home',
    '/topic/home',
    '/delivery/home',
    '/dating/home',
    '/photograph/home',
  ]

  const appLayoutPaths = [
    '/home',
    '/info',
    '/profile',
    '/settings',
    '/info/announcements',
    '/info/announcements/1',
    '/info/services',
    '/info/interactions',
    '/social/chats',
    '/social/chat/1',
    '/social/search',
    '/social/privacy',
    '/social/blocks',
  ]

  const signedOutOrExcludedPaths = [
    '/login',
    '/about',
    '/about/security',
    '/about/account',
    '/agreement',
    '/policy/privacy',
    '/policy/cookie',
    '/policy/social',
    '/policy/secondhand',
    '/policy/errand',
    '/policy/lostandfound',
    '/policy/third-party-services',
    '/policy/intellectualproperty',
    '/license',
    '/download',
    '/unknown-page-404',
  ]

  it('wraps signed-in standalone feature pages and community pages in the App.vue desktop shell', () => {
    for (const path of [...standaloneFeaturePaths, ...communityPaths]) {
      const resolved = router.resolve(path)
      expect(shouldUseDesktopShell(resolved), path).toBe(true)
      expect(hasDesktopSidebar(resolved), path).toBe(true)
    }
  })

  it('redirects legacy feature aliases onto desktop-shell routes', () => {
    for (const [alias, target] of legacyRedirectTargets) {
      const aliasRoute = router.resolve(alias)
      const redirect = aliasRoute.matched[0]?.redirect
      expect(redirect, alias).toBe(target)
      expect(shouldUseDesktopShell(router.resolve(target)), target).toBe(true)
    }
  })

  it('does not double-wrap AppLayout routes while still marking them as having the desktop sidebar', () => {
    for (const path of appLayoutPaths) {
      const resolved = router.resolve(path)
      expect(shouldUseDesktopShell(resolved), path).toBe(false)
      expect(hasDesktopSidebar(resolved), path).toBe(true)
    }
  })

  it('keeps signed-out, policy, about, download, and 404 routes without the sidebar', () => {
    for (const path of signedOutOrExcludedPaths) {
      const resolved = router.resolve(path)
      expect(shouldUseDesktopShell(resolved), path).toBe(false)
      expect(hasDesktopSidebar(resolved), path).toBe(false)
    }
  })
})
