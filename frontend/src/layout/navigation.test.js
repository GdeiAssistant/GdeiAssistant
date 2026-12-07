import { describe, expect, it } from 'vitest'
import router from '@/router'
import {
  USER_FEATURES_MIGRATION_KEY,
  USER_FEATURES_STORAGE_KEY,
  migrateLegacyFeatureConfig,
  createFooterItems,
  createNavItems,
  isSidebarItemActive,
  readFeatureVisibilityConfig,
  resolveRouteTitle
} from './navigation'

describe('layout navigation i18n', () => {
  const messages = {
    'tab.home': 'Home',
    'sidebar.schedule': 'Schedule',
    'sidebar.grade': 'Grades',
    'feature.collection.name': 'Library',
    'feature.card.name': 'Campus Card',
    'sidebar.social': 'Social',
    'tab.info': 'Info',
    'tab.profile': 'Profile',
    'sidebar.settings': 'Settings',
    'sidebar.about': 'About',
    'profile.title': 'Profile',
    'profile.avatar': 'Avatar'
  }

  const t = (key) => messages[key] ?? key

  it('creates sidebar labels and paths in the desktop order from translation keys', () => {
    const navItems = createNavItems(t)
    expect(navItems.map((item) => item.label)).toEqual([
      'Home',
      'Schedule',
      'Grades',
      'Library',
      'Campus Card',
      'Social',
      'Info',
      'Profile'
    ])
    expect(navItems.map((item) => item.path)).toEqual([
      '/home',
      '/schedule',
      '/grade',
      '/library',
      '/card',
      '/topic/home',
      '/info',
      '/profile'
    ])
    expect(navItems.find((item) => item.path === '/info')?.showBadge).toBe(true)
    expect(navItems.filter((item) => item.desktopOnly).map((item) => item.path)).toEqual([
      '/schedule',
      '/grade',
      '/library',
      '/card',
      '/topic/home',
      '/info',
      '/profile'
    ])
    expect(createFooterItems(t).map((item) => item.label)).toEqual(['Settings', 'About'])
  })

  it('filters desktop sidebar entries according to feature visibility settings', () => {
    const hiddenAcademic = createNavItems(t, {
      schedule: false,
      grade: false,
      collection: false,
      card: false
    })
    expect(hiddenAcademic.map((item) => item.path)).toEqual([
      '/home',
      '/topic/home',
      '/info',
      '/profile'
    ])

    const legacyHidden = createNavItems(t, migrateLegacyFeatureConfig({ book: false, collection: false, cardInfo: false, card: false }))
    expect(legacyHidden.map((item) => item.path)).not.toContain('/library')
    expect(legacyHidden.map((item) => item.path)).not.toContain('/card')

    const topicHiddenOnly = createNavItems(t, { topic: false })
    expect(topicHiddenOnly.map((item) => item.path)).toContain('/express/home')
    expect(topicHiddenOnly.map((item) => item.path)).not.toContain('/topic/home')

    const socialHiddenLifeVisible = createNavItems(t, {
      topic: false,
      express: false,
      secret: false,
      dating: false,
      photograph: false
    })
    expect(socialHiddenLifeVisible.map((item) => item.label)).not.toContain('Social')
    expect(socialHiddenLifeVisible.map((item) => item.path)).not.toContain('/marketplace/home')

    const allCommunityHidden = createNavItems(t, {
      topic: false,
      ershou: false,
      delivery: false,
      lostandfound: false,
      secret: false,
      dating: false,
      express: false,
      photograph: false
    })
    expect(allCommunityHidden.map((item) => item.label)).not.toContain('Social')
    expect(allCommunityHidden.map((item) => item.path)).toEqual([
      '/home',
      '/schedule',
      '/grade',
      '/library',
      '/card',
      '/info',
      '/profile'
    ])
  })

  it('reads feature visibility config safely from storage', () => {
    expect(readFeatureVisibilityConfig({ getItem: () => null })).toEqual({})
    expect(readFeatureVisibilityConfig({ getItem: () => '{bad json' })).toEqual({})
    expect(
      readFeatureVisibilityConfig({
        getItem: (key) => (key === USER_FEATURES_STORAGE_KEY ? '{"grade":false}' : null)
      })
    ).toEqual({ grade: false })
  })

  it('prefers translated titleKey for route titles', () => {
    expect(resolveRouteTitle({ meta: { titleKey: 'profile.title' }, name: 'Profile' }, t)).toBe('Profile')
    expect(resolveRouteTitle({ meta: { titleKey: 'profile.avatar', title: '头像管理' } }, t)).toBe('Avatar')
  })

  it('highlights matching sidebar sections including new feature entries and community sub-routes', () => {
    const sidebarPaths = [
      '/home',
      '/schedule',
      '/grade',
      '/library',
      '/card',
      '/topic/home',
      '/info',
      '/profile',
      '/settings',
      '/about'
    ]
    const activeFor = (path) => sidebarPaths.filter((itemPath) => isSidebarItemActive(router.resolve(path), itemPath))

    expect(activeFor('/home')).toEqual(['/home'])
    expect(activeFor('/schedule')).toEqual(['/schedule'])
    expect(activeFor('/grade')).toEqual(['/grade'])
    expect(activeFor('/library')).toEqual(['/library'])
    expect(activeFor('/library/search')).toEqual(['/library'])
    expect(activeFor('/library/list')).toEqual(['/library'])
    expect(activeFor('/library/detail')).toEqual(['/library'])
    expect(activeFor('/library/borrow')).toEqual(['/library'])
    expect(activeFor('/card')).toEqual(['/card'])
    expect(activeFor('/card/records')).toEqual(['/card'])
    expect(activeFor('/card/list')).toEqual(['/card'])
    expect(activeFor('/card/info')).toEqual(['/card'])
    for (const socialPath of [
      '/topic/home',
      '/topic/detail/1',
      '/secret/home',
      '/express/detail/401',
      '/dating/home',
      '/photograph/home'
    ]) {
      expect(activeFor(socialPath), socialPath).toEqual(['/topic/home'])
    }
    expect(isSidebarItemActive(router.resolve('/secret/home'), '/express/home')).toBe(true)
    for (const lifePath of ['/marketplace/home', '/marketplace/detail/101', '/lostandfound/home', '/delivery/home']) {
      expect(activeFor(lifePath), lifePath).toEqual([])
    }

    expect(activeFor('/info')).toEqual(['/info'])
    expect(activeFor('/info/announcements')).toEqual(['/info'])
    expect(activeFor('/news')).toEqual(['/info'])
    expect(activeFor('/news/id/9')).toEqual(['/info'])
    expect(activeFor('/profile')).toEqual(['/profile'])
    expect(activeFor('/user/avatar-edit')).toEqual(['/profile'])
    expect(activeFor('/settings')).toEqual(['/settings'])
    expect(activeFor('/appearance')).toEqual(['/settings'])
    expect(activeFor('/user/privacy-setting')).toEqual(['/settings'])
    expect(activeFor('/user/feature-manage')).toEqual(['/settings'])
    expect(activeFor('/user/feedback')).toEqual(['/settings'])
    expect(activeFor('/user/download')).toEqual(['/settings'])
    expect(activeFor('/about')).toEqual(['/about'])

    for (const path of ['/cet', '/data', '/pe', '/spare', '/evaluate', '/kaoyan']) {
      expect(activeFor(path), path).toEqual([])
    }
  })
})

describe('legacy feature visibility', () => {
  const t = (key) => key
  const memory = (entries) => {
    const map = new Map(Object.entries(entries))
    return { getItem: (k) => (map.has(k) ? map.get(k) : null) }
  }

  it('keeps a library or card entry visible when either legacy id is enabled, as the home page does', () => {
    const config = migrateLegacyFeatureConfig({ book: true, collection: false, cardInfo: true, card: false })
    expect(config).toEqual({ collection: true, card: true })
    const paths = createNavItems(t, config).map((item) => item.path)
    expect(paths).toContain('/library')
    expect(paths).toContain('/card')
  })

  it('migrates an unmigrated stored config and leaves a migrated one alone', () => {
    const stored = JSON.stringify({ book: false })
    expect(readFeatureVisibilityConfig(memory({ [USER_FEATURES_STORAGE_KEY]: stored }))).toEqual({ collection: false })
    expect(
      readFeatureVisibilityConfig(memory({ [USER_FEATURES_STORAGE_KEY]: stored, [USER_FEATURES_MIGRATION_KEY]: '1' }))
    ).toEqual({ book: false })
  })

  it('keeps new-id settings as they are when no legacy id is present', () => {
    expect(migrateLegacyFeatureConfig({ collection: false, card: false })).toEqual({ collection: false, card: false })
    const paths = createNavItems(t, migrateLegacyFeatureConfig({ collection: false, card: false })).map((item) => item.path)
    expect(paths).not.toContain('/library')
    expect(paths).not.toContain('/card')
  })
})
