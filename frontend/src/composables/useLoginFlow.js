import { saveSessionSchool } from '@/services/schoolAccess'
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { login } from '@/api/user.js'
import { isLoginServiceFailure } from '@/utils/loadError.js'
import { useToast } from '@/composables/useToast'
import { resetSocialRealtimeOnAuthChange } from '@/composables/useSocialRealtime.js'
import { MOCK_ACCOUNT_USERNAME, MOCK_ACCOUNT_PASSWORD } from '@/constants/mock.js'

// 登录页同意记录的场景与政策版本，随登录请求一并提交
const LOGIN_CONSENT_METADATA = {
  consentScene: 'LOGIN',
  policyDate: '2026-10-07',
  effectiveDate: '2026-10-14'
}

/**
 * Login submission for the login page: validation, the request, token storage,
 * redirect, and the school picker's remember / SCHOOL_NOT_AVAILABLE hooks.
 * @param {{ school: ReturnType<typeof import('./useSchoolPicker.js').useSchoolPicker>, focusSchoolPicker: () => void }} options
 */
export function useLoginFlow({ school, focusSchoolPicker }) {
  const route = useRoute()
  const router = useRouter()
  const { t } = useI18n()
  const { error: showError, loading: showLoading, hideLoading } = useToast()
  const submitting = ref(false)
  const showImportHint = ref(false)
  watch(school.selectedSchool, () => { showImportHint.value = false })

  function resolveRedirectTarget() {
    const target = typeof route.query?.redirect === 'string' ? route.query.redirect : ''
    if (target.startsWith('/') && !target.startsWith('//') && target !== '/login') {
      return target
    }
    return '/home'
  }

  async function onSchoolUnavailable(schoolId) {
    await school.handleSchoolUnavailable(schoolId)
    if (school.showPicker.value && school.unavailableSchool.value?.name) {
      focusSchoolPicker()
    } else {
      showError(t('loginPage.school.unavailable'))
    }
  }

  async function performLogin(account, secret, consentMetadata = {}, { trackSchool = false } = {}) {
    if (submitting.value) return
    submitting.value = true
    showImportHint.value = false
    const selected = trackSchool ? school.selectedSchool.value : null
    function offerTimetableImport(error) {
      if (selected?.experimental && selected === school.selectedSchool.value && isLoginServiceFailure(error)) {
        showImportHint.value = true
      }
    }
    showLoading(t('loginPage.loading'))
    const schoolId = consentMetadata.schoolId
    try {
      const res = await login(account, secret, consentMetadata)
      hideLoading()
      // 仅当后端返回 code === 200 时存 Token 并跳转；401 或其他错误码展示后端 message 并停留在登录页
      if (res && res.code === 200 && res.data && res.data.token) {
        localStorage.setItem('token', res.data.token)
        if (trackSchool) school.rememberSchool(schoolId)
        saveSessionSchool(schoolId ? selected : null)
        resetSocialRealtimeOnAuthChange()
        router.push(resolveRedirectTarget())
      } else {
        offerTimetableImport(res)
        showError(res?.message || t('loginPage.failed'))
      }
    } catch (err) {
      hideLoading()
      // 通用错误提示由 request.js 展示，登录页只补充与学校有关的提示。
      if (school.isSchoolUnavailableError(err)) await onSchoolUnavailable(schoolId)
      else offerTimetableImport(err)
    } finally {
      submitting.value = false
    }
  }

  /** Campus-credential form submit; `schoolId` is added only for a non-default school. */
  async function submitCredentials({ username, password, policyConsent, campusCredentialConsent }) {
    if (!username.trim() || !password.trim()) {
      showError(t('loginPage.incompleteFields'))
      return
    }
    if (!policyConsent) {
      showError(t('loginPage.policyConsentRequired'))
      return
    }
    const schoolId = school.loginSchoolId()
    await performLogin(username.trim(), password, {
      campusCredentialConsent,
      ...LOGIN_CONSENT_METADATA,
      ...(schoolId ? { schoolId } : {})
    }, { trackSchool: true })
  }

  /** Public demo site entry: unchanged demo login, never with a school. */
  async function enterDemo() {
    await performLogin(MOCK_ACCOUNT_USERNAME, MOCK_ACCOUNT_PASSWORD)
  }

  return { submitting, showImportHint, submitCredentials, enterDemo }
}
