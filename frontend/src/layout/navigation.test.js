import { describe, expect, it } from 'vitest'
import router from '@/router'
import { createFooterItems, createNavItems, isSidebarItemActive, resolveRouteTitle } from './navigation'

describe('layout navigation i18n', () => {
  const messages = {
    'tab.home': 'Home',
    'tab.info': 'Info',
    'tab.profile': 'Profile',
    'sidebar.settings': 'Settings',
    'sidebar.about': 'About',
    'profile.title': 'Profile',
    'profile.avatar': 'Avatar'
  }

  const t = (key) => messages[key] ?? key

  it('creates sidebar labels from translation keys', () => {
    expect(createNavItems(t).map((item) => item.label)).toEqual(['Home', 'Info', 'Profile'])
    const navItems = createNavItems(t)
    expect(navItems.map((item) => item.path)).toEqual(['/home', '/info', '/profile'])
    expect(navItems.find((item) => item.path === '/info')?.showBadge).toBe(true)
    expect(navItems.filter((item) => item.desktopOnly).map((item) => item.path)).toEqual(['/info', '/profile'])
    expect(createFooterItems(t).map((item) => item.label)).toEqual(['Settings', 'About'])
  })

  it('prefers translated titleKey for route titles', () => {
    expect(resolveRouteTitle({ meta: { titleKey: 'profile.title' }, name: 'Profile' }, t)).toBe('Profile')
    expect(resolveRouteTitle({ meta: { titleKey: 'profile.avatar', title: '头像管理' } }, t)).toBe('Avatar')
  })

  it('highlights matching sidebar sections for standalone subpages and leaves unmatched feature pages inactive', () => {
    const sidebarPaths = ['/home', '/info', '/profile', '/settings', '/about']
    const activeFor = (path) => sidebarPaths.filter((itemPath) => isSidebarItemActive(router.resolve(path), itemPath))

    expect(activeFor('/home')).toEqual(['/home'])
    expect(activeFor('/info')).toEqual(['/info'])
    expect(activeFor('/info/announcements')).toEqual(['/info'])
    expect(activeFor('/news')).toEqual(['/info'])
    expect(activeFor('/news/id/9')).toEqual(['/info'])
    expect(activeFor('/profile')).toEqual(['/profile'])
    expect(activeFor('/user/avatar-edit')).toEqual(['/profile'])
    expect(activeFor('/settings')).toEqual(['/settings'])
    expect(activeFor('/appearance')).toEqual(['/settings'])
    expect(activeFor('/user/privacy-setting')).toEqual(['/settings'])
    expect(activeFor('/user/feedback')).toEqual(['/settings'])
    expect(activeFor('/user/download')).toEqual(['/settings'])

    for (const path of ['/grade', '/schedule', '/cet', '/library', '/card', '/data', '/pe', '/marketplace/home']) {
      expect(activeFor(path), path).toEqual([])
    }
  })
})
