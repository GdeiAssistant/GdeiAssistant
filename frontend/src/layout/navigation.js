import { Home, Bell, UserRound, Settings, Info } from 'lucide-vue-next'

export function createNavItems(t) {
  return [
    { label: t('tab.home'), icon: Home, path: '/home' },
    { label: t('tab.info'), icon: Bell, path: '/info', showBadge: true, desktopOnly: true },
    { label: t('tab.profile'), icon: UserRound, path: '/profile', desktopOnly: true }
  ]
}

export function createFooterItems(t) {
  return [
    { label: t('sidebar.settings'), icon: Settings, path: '/settings' },
    { label: t('sidebar.about'), icon: Info, path: '/about' }
  ]
}

export function resolveRouteTitle(route, t) {
  if (route.meta?.titleKey) {
    return t(route.meta.titleKey)
  }
  return route.meta?.title || route.name?.toString() || ''
}

export function isSidebarItemActive(route, itemPath) {
  if (!route || !itemPath) return false
  const explicitActive = route.meta?.sidebarActive
  if (explicitActive) {
    return explicitActive === itemPath
  }
  const routePath = route.path || ''
  return routePath === itemPath || routePath.startsWith(itemPath + '/')
}
