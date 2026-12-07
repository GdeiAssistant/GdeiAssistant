// Feature groups shared by all four clients (owner decision 2026-12-07):
// second-hand, lost-and-found and errands are life services, not social.
export const FEATURE_GROUPS = Object.freeze({
  study: ['grade', 'schedule', 'cet', 'kaoyan', 'pe', 'evaluate', 'spare', 'collection'],
  life: ['card', 'data', 'ershou', 'lostandfound', 'delivery'],
  social: ['topic', 'express', 'secret', 'dating', 'photograph']
})

const GROUP_BY_FEATURE = Object.freeze(
  Object.fromEntries(Object.entries(FEATURE_GROUPS).flatMap(([group, ids]) => ids.map((id) => [id, group])))
)

export function featureGroupOf(featureId) {
  return GROUP_BY_FEATURE[featureId] || 'study'
}
