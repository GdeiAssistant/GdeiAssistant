<script setup>
import { resetSocialRealtimeOnAuthChange } from '../composables/useSocialRealtime.js'
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { Eye, EyeOff } from 'lucide-vue-next'
import LoginSkyline from '@/components/ui/LoginSkyline.vue'
import { login } from '../api/user.js'
import { useToast } from '@/composables/useToast'
import { isDemoMockBuild, isMockMode, toggleDataSourceMode } from '@/services/data-source.js'
import { MOCK_ACCOUNT_USERNAME, MOCK_ACCOUNT_PASSWORD, getMockCredentialsHint } from '@/constants/mock.js'
import { LOCALE_OPTIONS, resolveSupportedLocale } from '@/constants/localeOptions'
import { setLocale } from '@/i18n'

const route = useRoute()
const router = useRouter()
const { t, locale } = useI18n()
const { error: showError, loading: showLoading, hideLoading } = useToast()

const username = ref('')
const password = ref('')
const showPassword = ref(false)
const submitting = ref(false)
// 公开演示站强制启用本地演示入口；本地开发构建保留数据源开关；正式 Web 构建沿用真实登录
const isDemoSite = isDemoMockBuild()
const isDemoMockEnabled = import.meta.env.DEV || isDemoSite
const mockMode = ref(isMockMode())
const policyConsent = ref(false)
const campusCredentialConsent = ref(false)

// 未登录时也能切换语言：浏览器语言自动识别可能不是用户想要的
const localeOptions = LOCALE_OPTIONS
function onLocaleChange(event) {
  setLocale(resolveSupportedLocale(event.target.value))
}

function fillMockCredentials() {
  username.value = MOCK_ACCOUNT_USERNAME
  password.value = MOCK_ACCOUNT_PASSWORD
}

if (mockMode.value) {
  fillMockCredentials()
}

function toggleMock() {
  toggleDataSourceMode()
  mockMode.value = isMockMode()
  if (mockMode.value) {
    fillMockCredentials()
  } else {
    username.value = ''
    password.value = ''
  }
}

function resolveRedirectTarget() {
  const target = typeof route.query?.redirect === 'string' ? route.query.redirect : ''
  if (target.startsWith('/') && !target.startsWith('//') && target !== '/login') {
    return target
  }
  return '/home'
}

async function performLogin(account, secret, consentMetadata = {}) {
  if (submitting.value) return
  submitting.value = true
  showLoading(t('loginPage.loading'))
  try {
    const res = await login(account, secret, consentMetadata)
    hideLoading()
    // 仅当后端返回 code === 200 时存 Token 并跳转；401 或其他错误码展示后端 message 并停留在登录页
    if (res && res.code === 200 && res.data && res.data.token) {
      localStorage.setItem('token', res.data.token)
      resetSocialRealtimeOnAuthChange()
      router.push(resolveRedirectTarget())
    } else {
      showError(res?.message || t('loginPage.failed'))
    }
  } catch (err) {
    hideLoading()
    // 错误提示由 request.js 全局拦截器统一展示（如账号或密码错误、网络连接失败等），此处仅关闭加载态
  } finally {
    submitting.value = false
  }
}

async function handleLogin() {
  if (!username.value.trim() || !password.value.trim()) {
    showError(t('loginPage.incompleteFields'))
    return
  }
  if (!policyConsent.value) {
    showError(t('loginPage.policyConsentRequired'))
    return
  }
  await performLogin(username.value.trim(), password.value, {
    campusCredentialConsent: campusCredentialConsent.value,
    consentScene: 'LOGIN',
    policyDate: '2026-10-07',
    effectiveDate: '2026-10-14'
  })
}

async function enterDemo() {
  await performLogin(MOCK_ACCOUNT_USERNAME, MOCK_ACCOUNT_PASSWORD)
}
</script>

<template>
  <main class="login-page">
    <section class="login-visual" aria-hidden="true">
      <LoginSkyline class="login-visual__skyline" />
      <div class="login-visual__top">
        <img class="login-visual__mark" src="/favicon.svg" alt="" width="40" height="40" />
        <span class="login-visual__edition">{{ t('loginPage.editionLabel') }}</span>
      </div>
      <div class="login-visual__card">
        <p class="login-visual__eyebrow editorial-eyebrow">{{ t('loginPage.subtitle') }}</p>
        <h2 class="editorial-serif">{{ t('loginPage.title') }}</h2>
      </div>
    </section>

    <section class="login-panel" aria-labelledby="login-title">
      <div class="login-panel__top">
        <div class="login-panel__brand">
          <img class="login-panel__logo" src="/favicon.svg" alt="" width="44" height="44" />
          <div>
            <p class="editorial-eyebrow login-panel__kicker">{{ t('loginPage.editionLabel') }}</p>
            <h1 id="login-title" class="editorial-serif">{{ t('loginPage.title') }}</h1>
            <p>{{ t('loginPage.subtitle') }}</p>
          </div>
        </div>

        <label class="login-locale">
          <span class="sr-only">{{ t('appearance.language.label') }}</span>
          <select :value="locale" @change="onLocaleChange">
            <option v-for="option in localeOptions" :key="option.code" :value="option.code" :lang="option.code">{{ option.label }}</option>
          </select>
        </label>
      </div>

      <template v-if="isDemoSite">
        <div class="login-mock login-mock--active">
          <div class="login-mock__top">
            <div class="login-mock__title">
              <span>{{ t('loginPage.mockMode') }}</span>
              <strong class="login-mock__badge">{{ t('loginPage.demoBadge') }}</strong>
            </div>
          </div>
          <p class="login-mock__desc">{{ t('loginPage.demoDescription') }}</p>
          <div class="login-mock__hint">
            <p class="tabular-num">{{ getMockCredentialsHint(locale) }}</p>
          </div>
        </div>

        <button type="button" class="login-submit" @click="enterDemo">
          {{ t('loginPage.enterDemo') }}
        </button>
      </template>

      <template v-else>
        <div v-if="isDemoMockEnabled" class="login-mock" :class="{ 'login-mock--active': mockMode }">
          <div class="login-mock__top">
            <div class="login-mock__title">
              <span>{{ t('loginPage.mockMode') }}</span>
              <strong v-if="mockMode" class="login-mock__badge">{{ t('loginPage.mockActive') }}</strong>
            </div>
            <button
              type="button"
              role="switch"
              :aria-checked="mockMode"
              :aria-label="t('loginPage.mockMode')"
              class="login-switch"
              :class="{ 'login-switch--on': mockMode }"
              @click="toggleMock"
            >
              <span />
            </button>
          </div>
          <div v-if="mockMode" class="login-mock__hint">
            <p class="tabular-num">{{ `${getMockCredentialsHint(locale)}${t('loginPage.autoFilledSuffix')}` }}</p>
            <button type="button" class="login-mock__fill" @click="fillMockCredentials">
              {{ t('loginPage.fillMockAction') }}
            </button>
          </div>
        </div>

        <form class="login-form" @submit.prevent="handleLogin">
          <label class="login-field">
            <span>{{ t('loginPage.usernameLabel') }}</span>
            <input
              v-model="username"
              type="text"
              maxlength="20"
              autocomplete="username"
              :placeholder="t('loginPage.usernamePlaceholder')"
            />
          </label>

          <label class="login-field">
            <span>{{ t('loginPage.passwordLabel') }}</span>
            <div class="login-password-wrap">
              <input
                v-model="password"
                :type="showPassword ? 'text' : 'password'"
                maxlength="35"
                autocomplete="current-password"
                :placeholder="t('loginPage.passwordPlaceholder')"
              />
              <button
                type="button"
                class="login-password-toggle"
                :aria-label="showPassword ? t('loginPage.hidePassword') : t('loginPage.showPassword')"
                @click="showPassword = !showPassword"
              >
                <EyeOff v-if="showPassword" :size="18" aria-hidden="true" />
                <Eye v-else :size="18" aria-hidden="true" />
              </button>
            </div>
          </label>

          <label class="login-consent">
            <input v-model="policyConsent" type="checkbox" />
            <span>
              {{ t('loginPage.policyConsentLabel') }}
              （<router-link to="/agreement">{{ t('loginPage.agreementLink') }}</router-link>
              {{ t('loginPage.and') }}
              <router-link to="/policy/privacy">{{ t('loginPage.privacyLink') }}</router-link>）
            </span>
          </label>

          <label class="login-consent">
            <input v-model="campusCredentialConsent" type="checkbox" />
            <span>{{ t('loginPage.campusConsentLabel') }}</span>
          </label>

          <button type="submit" class="login-submit" :disabled="submitting">
            {{ submitting ? t('loginPage.loading') : t('loginPage.submit') }}
          </button>
        </form>

        <div class="login-panel__notice">
          {{ t('loginPage.credentialNotice') }}
        </div>
      </template>

      <div class="login-links">
        <p>
          {{ t('loginPage.accountHelpPrefix') }}
          <router-link to="/about/account">{{ t('loginPage.accountHelpLink') }}</router-link>
        </p>
        <p>
          {{ t('loginPage.agreementPrefix') }}
          <router-link to="/agreement">{{ t('loginPage.agreementLink') }}</router-link>
          {{ t('loginPage.and') }}
          <router-link to="/policy/privacy">{{ t('loginPage.privacyLink') }}</router-link>
        </p>
      </div>
    </section>
  </main>
</template>

<style scoped>
.login-page {
  position: relative;
  display: grid;
  min-height: 100vh;
  grid-template-columns: minmax(0, 1fr) minmax(400px, 520px);
  background-color: var(--c-bg);
  background-image: var(--paper-noise);
  background-repeat: repeat;
}

/* Brand column: solid deep brand green, faint Lingnan skyline anchored at the bottom */
.login-visual {
  position: sticky;
  top: 0;
  display: flex;
  height: 100vh;
  flex-direction: column;
  justify-content: space-between;
  overflow: hidden;
  padding: 40px 48px clamp(176px, 25vh, 240px);
  background: var(--c-brand-deep);
  color: var(--c-on-brand-deep);
}

.login-visual__skyline {
  z-index: 0;
  opacity: 0.24;
}

[data-theme="dark"] .login-visual__skyline {
  opacity: 0.55;
}

.login-visual__top,
.login-visual__card {
  position: relative;
  z-index: 1;
}

.login-visual__top {
  display: flex;
  align-items: center;
  gap: 12px;
}

.login-visual__edition {
  font-size: var(--ds-font-caption);
  font-weight: 600;
  letter-spacing: 0.06em;
  color: var(--c-on-band-muted);
}

.login-visual__mark {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  box-shadow: 0 0 0 1px color-mix(in srgb, var(--c-on-brand-deep) 18%, transparent);
}

.login-visual__card {
  max-width: 480px;
  padding-top: 24px;
  border-top: 1px solid color-mix(in srgb, var(--c-on-brand-deep) 24%, transparent);
}

.login-visual__eyebrow {
  margin: 0 0 10px;
  color: var(--c-on-band-muted);
}

.login-visual h2 {
  margin: 0;
  color: var(--c-on-brand-deep);
  font-size: clamp(36px, 4.4vw, 54px);
  font-weight: 700;
  line-height: 1.12;
}

.login-panel__top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.login-panel__kicker {
  margin: 0 0 4px;
}

/* Language switch, available before sign-in */
.login-locale {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--c-text-2);
  font-size: 13px;
}

.login-locale select {
  min-height: 36px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control, 10px);
  background: var(--c-surface);
  color: var(--c-text-1);
  font: inherit;
  font-size: 13px;
  padding: 0 8px;
}

.login-locale select:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}

/* Form column */
.login-panel {
  display: flex;
  flex-direction: column;
  gap: 20px;
  justify-content: center;
  padding: 48px clamp(24px, 4vw, 56px);
  border-left: 1px solid var(--c-border);
  background: var(--c-surface);
}

.login-panel__brand {
  display: flex;
  align-items: center;
  gap: 14px;
}

.login-panel__logo {
  display: none;
  width: 44px;
  height: 44px;
  flex: none;
  border-radius: 11px;
}

.login-panel h1 {
  margin: 0;
  color: var(--c-text-1);
  font-size: clamp(20px, 5vw, 24px);
  font-weight: 700;
  line-height: 1.3;
  text-wrap: balance;
}

.login-panel__brand p {
  margin: 4px 0 0;
  color: var(--c-text-2);
  font-size: var(--ds-font-callout);
}

.login-panel__notice {
  padding: 12px 14px;
  border: 1px solid color-mix(in srgb, var(--c-primary) 22%, var(--c-border));
  border-radius: var(--radius-control);
  background: var(--c-primary-soft);
  color: var(--c-text-1);
  font-size: var(--ds-font-caption);
  line-height: 1.7;
}

.login-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.login-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.login-field span {
  color: var(--c-text-1);
  font-size: 13px;
  font-weight: 600;
}

.login-field input {
  width: 100%;
  min-height: 44px;
  padding: 0 14px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-bg);
  color: var(--c-text-1);
  font-size: var(--ds-font-body);
  outline: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, background-color 0.15s ease;
}

.login-field input:hover {
  border-color: color-mix(in srgb, var(--c-text-3) 50%, var(--c-border));
}

.login-field input:focus {
  border-color: var(--c-primary);
  background: var(--c-surface);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--c-primary) 18%, transparent);
}

.login-password-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.login-password-wrap input {
  padding-right: 44px;
}

.login-password-toggle {
  position: absolute;
  right: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
}

.login-password-toggle:hover {
  color: var(--c-text-1);
}

.login-consent a {
  color: var(--c-primary);
  text-decoration: none;
}

.login-submit:disabled {
  opacity: 0.65;
  cursor: not-allowed;
}

.login-consent {
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr);
  gap: 10px;
  align-items: start;
  color: var(--c-text-2);
  font-size: var(--ds-font-caption);
  line-height: 1.7;
  cursor: pointer;
}

.login-consent input {
  width: 18px;
  height: 18px;
  margin: 2px 0 0;
  accent-color: var(--c-primary);
  cursor: pointer;
}

.login-submit {
  min-height: 46px;
  border: 0;
  border-radius: var(--radius-control);
  background: var(--c-primary);
  color: var(--c-on-primary);
  font: inherit;
  font-size: var(--ds-font-body);
  font-weight: 650;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.login-submit:hover {
  background: var(--c-primary-hover);
}

.login-submit:focus-visible {
  outline: 2px solid var(--c-primary);
  outline-offset: 2px;
}

.login-mock {
  padding: 12px 14px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-bg);
}

.login-mock--active {
  border-color: color-mix(in srgb, var(--c-primary) 38%, var(--c-border));
  background: var(--c-primary-soft);
}

.login-mock__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  color: var(--c-text-1);
  font-size: 13px;
  font-weight: 600;
}

.login-mock__title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.login-mock__badge {
  border-radius: 999px;
  background: var(--c-surface);
  color: var(--c-primary);
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
}

.login-mock__fill {
  flex: none;
  border: 1px solid color-mix(in srgb, var(--c-primary) 32%, var(--c-border));
  border-radius: 6px;
  background: var(--c-surface);
  color: var(--c-primary);
  font: inherit;
  font-size: var(--ds-font-caption);
  font-weight: 600;
  padding: 3px 8px;
  cursor: pointer;
}

.login-switch {
  position: relative;
  width: 40px;
  height: 24px;
  flex: none;
  border: 0;
  border-radius: 999px;
  background: var(--c-fill-3);
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.login-switch span {
  position: absolute;
  top: 3px;
  left: 3px;
  width: 18px;
  height: 18px;
  border-radius: 999px;
  background: var(--c-on-brand-deep);
  box-shadow: 0 1px 2px var(--c-shadow);
  transition: transform 0.15s ease;
}

.login-switch--on {
  background: var(--c-primary);
}

.login-switch--on span {
  transform: translateX(16px);
}

.login-mock__desc {
  margin: 8px 0 0;
  color: var(--c-text-1);
  font-size: 13px;
  line-height: 1.65;
}

.login-mock__hint {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-top: 8px;
  color: var(--c-text-2);
  font-size: var(--ds-font-caption);
  line-height: 1.6;
}

.login-mock__hint p {
  margin: 0;
}

.login-mock__hint strong {
  flex: none;
  color: var(--c-primary);
  font-weight: 600;
}

.login-links {
  color: var(--c-text-2);
  font-size: var(--ds-font-caption);
  line-height: 1.8;
}

.login-links p {
  margin: 0;
}

.login-links a {
  font-weight: 500;
}

.login-third-party {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 16px;
  border-top: 1px solid var(--c-divider);
  color: var(--c-text-3);
  font-size: var(--ds-font-caption);
}

.login-third-party > div {
  display: flex;
  gap: 8px;
}

.login-third-party button {
  display: grid;
  width: 40px;
  height: 40px;
  place-items: center;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-surface);
  cursor: pointer;
}

.login-third-party button:hover {
  border-color: color-mix(in srgb, var(--c-primary) 45%, var(--c-border));
}

.login-third-party img {
  width: 20px;
  height: 20px;
  object-fit: contain;
}

[data-theme="dark"] .login-third-party img {
  filter: brightness(1.1);
}

@media (max-width: 900px) {
  .login-page {
    grid-template-columns: minmax(0, 1fr);
    overflow-x: hidden;
  }

  .login-visual {
    position: absolute;
    inset: 0;
    top: 0;
    height: auto;
    padding: 0;
    background: transparent;
    /* The brand column's light foreground does not apply on the page background.
       LoginSkyline sets its own light/dark palette either way. */
    color: var(--c-text-1);
    pointer-events: none;
    z-index: 0;
  }

  .login-visual__top,
  .login-visual__card {
    display: none;
  }

  .login-visual__skyline {
    opacity: 0.9;
  }

  [data-theme="dark"] .login-visual__skyline {
    opacity: 0.9;
  }

  .login-panel {
    position: relative;
    z-index: 1;
    justify-content: flex-start;
    min-height: 100vh;
    padding: 32px 16px calc(clamp(132px, 28.4vw + 24px, 256px) + env(safe-area-inset-bottom, 0px));
    border-left: 0;
    background: transparent;
  }

  .login-panel__logo {
    display: block;
  }

  .login-field input {
    background: var(--c-surface);
  }
}

@media (min-width: 901px) and (max-height: 760px) {
  .login-panel {
    justify-content: flex-start;
  }
}
</style>
