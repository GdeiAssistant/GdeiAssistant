/**
 * Whether repeating the same request may succeed.
 * Older endpoints answer HTTP 200 with success=false: codes from 50000 are server problems,
 * every other rejection (deleted, taken down, sold) stays the same on a retry.
 */
export function isTemporaryFailure(error) {
  if (!error?.response) return true
  return error.status === 429 || error.status >= 500 || Number(error.businessCode) >= 50000
}
