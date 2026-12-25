export const USER_FEATURES_STORAGE_KEY = 'user_features_config'
export const USER_FEATURES_CHANGED_EVENT = 'user-features-changed'
export const USER_FEATURES_MIGRATION_KEY = 'user_features_migrated_v2'

// Folds the pre-v2 ids (book, cardInfo) into collection/card; an entry stays
// visible if any of its ids that are actually set is not false. Home stores the
// result once; the site header applies the same rule to an unmigrated config so both agree.
export function migrateLegacyFeatureConfig(config) {
  if (!config || typeof config !== 'object') return config
  const next = { ...config }
  const groups = [
    ['collection', ['book', 'collection'], 'book'],
    ['card', ['cardInfo', 'card'], 'cardInfo']
  ]
  for (const [target, ids, legacy] of groups) {
    const present = ids.filter((k) => k in next)
    if (present.length > 0) {
      next[target] = present.some((k) => next[k] !== false)
      delete next[legacy]
    }
  }
  return next
}
