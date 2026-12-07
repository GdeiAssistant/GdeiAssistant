import {
  BarChart3,
  Bell,
  CalendarDays,
  CreditCard,
  Home,
  Info,
  Library,
  MessagesSquare,
  Settings,
  UserRound
} from 'lucide-vue-next'
import {
  USER_FEATURES_CHANGED_EVENT,
  USER_FEATURES_MIGRATION_KEY,
  USER_FEATURES_STORAGE_KEY,
  migrateLegacyFeatureConfig
} from '@/constants/featureVisibility'

export { USER_FEATURES_CHANGED_EVENT, USER_FEATURES_MIGRATION_KEY, USER_FEATURES_STORAGE_KEY, migrateLegacyFeatureConfig }


const SOCIAL_NAV_CANDIDATES = [
  { featureId: 'topic', path: '/topic/home' },
  { featureId: 'express', path: '/express/home' },
  { featureId: 'secret', path: '/secret/home' },
  { featureId: 'dating', path: '/dating/home' },
  { featureId: 'photograph', path: '/photograph/home' }
]

const SOCIAL_PREFIXES = SOCIAL_NAV_CANDIDATES.map((candidate) => candidate.path.replace(/\/home$/, ''))

function isSocialPath(path = '') {
  return SOCIAL_PREFIXES.some((prefix) => path === prefix || path.startsWith(prefix + '/'))
}

export function readFeatureVisibilityConfig(storage = globalThis?.localStorage) {
  try {
    const raw = storage?.getItem?.(USER_FEATURES_STORAGE_KEY)
    if (!raw) return {}
    const parsed = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return {}
    return storage?.getItem?.(USER_FEATURES_MIGRATION_KEY) ? parsed : migrateLegacyFeatureConfig(parsed)
  } catch (_) {
    return {}
  }
}

export function isFeatureVisible(featureId, featureConfig = null) {
  if (!featureConfig || typeof featureConfig !== 'object') return true
  return featureConfig[featureId] !== false
}

function resolveSocialPath(featureConfig) {
  const visible = SOCIAL_NAV_CANDIDATES.find((candidate) =>
    isFeatureVisible(candidate.featureId, featureConfig)
  )
  return visible ? visible.path : null
}

export function createNavItems(t, featureConfig = null) {
  const items = [
    { label: t('tab.home'), icon: Home, path: '/home' },
    { label: t('sidebar.schedule'), icon: CalendarDays, path: '/schedule', featureId: 'schedule', desktopOnly: true },
    { label: t('sidebar.grade'), icon: BarChart3, path: '/grade', featureId: 'grade', desktopOnly: true },
    { label: t('feature.collection.name'), icon: Library, path: '/library', featureId: 'collection', desktopOnly: true },
    { label: t('feature.card.name'), icon: CreditCard, path: '/card', featureId: 'card', desktopOnly: true }
  ]

  const socialPath = resolveSocialPath(featureConfig)
  if (socialPath) {
    items.push({
      label: t('sidebar.social'),
      icon: MessagesSquare,
      path: socialPath,
      desktopOnly: true
    })
  }

  items.push(
    { label: t('tab.info'), icon: Bell, path: '/info', showBadge: true, desktopOnly: true },
    { label: t('tab.profile'), icon: UserRound, path: '/profile', desktopOnly: true }
  )

  return items.filter((item) => !item.featureId || isFeatureVisible(item.featureId, featureConfig))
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
  if (isSocialPath(itemPath)) {
    return isSocialPath(routePath)
  }
  return routePath === itemPath || routePath.startsWith(itemPath + '/')
}
