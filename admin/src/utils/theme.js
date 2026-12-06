export const ADMIN_THEME_KEY = 'gdei_admin_theme'
const LEGACY_ADMIN_ACCENT_KEY = 'gdei_admin_accent'

// Reading localStorage throws when the browser blocks site storage; treat that as no storage.
function siteStorage() {
  try {
    return globalThis.localStorage
  } catch {
    return null
  }
}

// With no saved choice, follow the system setting, as index.html does before the app loads.
export function readAdminTheme(storage = siteStorage(), media = (query) => globalThis.matchMedia?.(query)) {
  let saved = null
  try {
    saved = storage?.getItem?.(ADMIN_THEME_KEY)
  } catch {
    // ignore storage access errors
  }
  if (saved === 'dark' || saved === 'light') return saved
  try {
    return media?.('(prefers-color-scheme: dark)')?.matches ? 'dark' : 'light'
  } catch {
    return 'light'
  }
}

export function applyAdminTheme(theme, root = globalThis.document?.documentElement) {
  const normalized = theme === 'dark' ? 'dark' : 'light'
  root?.setAttribute?.('data-theme', normalized)
  root?.removeAttribute?.('data-accent')
  return normalized
}

export function clearLegacyAdminAccent(
  storage = siteStorage(),
  root = globalThis.document?.documentElement
) {
  try {
    storage?.removeItem?.(LEGACY_ADMIN_ACCENT_KEY)
  } catch {
    // ignore storage access errors
  }
  root?.removeAttribute?.('data-accent')
}

export function initAdminTheme(
  storage = siteStorage(),
  root = globalThis.document?.documentElement,
  media = (query) => globalThis.matchMedia?.(query)
) {
  clearLegacyAdminAccent(storage, root)
  const theme = readAdminTheme(storage, media)
  return applyAdminTheme(theme, root)
}

export function toggleAdminTheme(
  currentTheme,
  storage = siteStorage(),
  root = globalThis.document?.documentElement
) {
  const next = currentTheme === 'dark' ? 'light' : 'dark'
  try {
    storage?.setItem?.(ADMIN_THEME_KEY, next)
  } catch {
    // ignore storage access errors
  }
  return applyAdminTheme(next, root)
}
