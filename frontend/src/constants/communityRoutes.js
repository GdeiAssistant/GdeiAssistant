export const COMMUNITY_PREFIXES = ['/marketplace', '/lostandfound', '/secret', '/express', '/topic', '/delivery', '/dating', '/photograph']

export function isCommunityPath(path = '') {
  return COMMUNITY_PREFIXES.some(prefix => path === prefix || path.startsWith(prefix + '/'))
}
