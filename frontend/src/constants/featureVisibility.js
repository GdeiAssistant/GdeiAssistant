export const USER_FEATURES_MIGRATION_KEY = 'user_features_migrated_v2'

// Folds the pre-v2 ids (book, cardInfo) into collection/card. Home stores the
// result once; the sidebar applies the same rule to an unmigrated config so both agree.
export function migrateLegacyFeatureConfig(config) {
  if (!config || typeof config !== 'object') return config
  const next = { ...config }
  const groups = [
    ['collection', ['book', 'collection'], 'book'],
    ['card', ['cardInfo', 'card'], 'cardInfo']
  ]
  for (const [target, ids, legacy] of groups) {
    if (ids.some((k) => k in next)) {
      next[target] = ids.some((k) => next[k] !== false)
      delete next[legacy]
    }
  }
  return next
}
