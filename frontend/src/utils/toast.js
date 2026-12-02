import i18n from '../i18n'
import { useToast } from '@/composables/useToast'

const t = (key) => i18n.global.t(key)

/**
 * 错误/警告提示：统一转发至 AppToast 通知栈，避免多套提示样式割裂。
 * @param {string} message - 友好文案
 */
export function showErrorTopTips(message) {
  const safeMessage = String(message || t('common.saveFailed'))
  const isRawError =
    /status code\s*\d+|network error|timeout|econnaborted|failed to fetch|load failed/i.test(safeMessage)
  const displayText = isRawError ? t('common.networkException') : safeMessage
  useToast().error(displayText)
}
