/**
 * Whether repeating the same request may succeed.
 * Older endpoints answer HTTP 200 with success=false and a business code defined by
 * `ErrorConstantUtils` (src/main/java/cn/gdeiassistant/common/constant/ErrorConstantUtils.java).
 * Only codes that describe a transient server/network condition are temporary: permanent
 * codes in the same 5xxxx range (EVALUATE_NOT_AVAILABLE=50002, ACCOUNT_GRADUATED=50003,
 * MONGODB_DATASOURCE_NOT_CONFIGURED=50401, REDIS_DATASOURCE_NOT_CONFIGURED=50501)
 * never recover, so they must not offer a retry.
 */
const TEMPORARY_BUSINESS_CODES = new Set([
  50001, // INTERNAL_SERVER_ERROR
  50301, // NETWORK_TIMEOUT
  50502 // CHARGE_IDEMPOTENCY_UNAVAILABLE
])

export function isTemporaryFailure(error) {
  if (!error?.response) return true
  return error.status === 429 || error.status >= 500 || TEMPORARY_BUSINESS_CODES.has(Number(error.businessCode))
}
