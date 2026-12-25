<script setup>
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { Eye, EyeOff } from 'lucide-vue-next'
import LingnanScene from '@/components/scenery/LingnanScene.vue'
import LoginSchoolPicker from '@/components/login/LoginSchoolPicker.vue'
import { useLoginFlow } from '@/composables/useLoginFlow.js'
import { useSchoolPicker } from '@/composables/useSchoolPicker.js'
import { isDemoMockBuild, isMockMode, toggleDataSourceMode } from '@/services/data-source.js'
import { MOCK_ACCOUNT_USERNAME, MOCK_ACCOUNT_PASSWORD, getMockCredentialsHint } from '@/constants/mock.js'
import { LOCALE_OPTIONS, resolveSupportedLocale } from '@/constants/localeOptions'
import { setLocale } from '@/i18n'

const { t, locale } = useI18n()

const username = ref('')
const password = ref('')
const showPassword = ref(false)
// 公开演示站强制启用本地演示入口；本地开发构建保留数据源开关；正式 Web 构建沿用真实登录
const isDemoSite = isDemoMockBuild()
const isDemoMockEnabled = import.meta.env.DEV || isDemoSite
const mockMode = ref(isMockMode())
const policyConsent = ref(false)
const campusCredentialConsent = ref(false)

// 多学校登录：列表加载前、加载失败或只有一所学校时，登录请求与原来完全一致（不带 schoolId）
const school = useSchoolPicker()
const showSchoolPicker = school.showPicker
const schoolPickerRef = ref(null)
onMounted(() => { if (!isDemoSite) school.loadSchools() })

const { submitting, showImportHint, submitCredentials, enterDemo } = useLoginFlow({
  school,
  focusSchoolPicker: () => schoolPickerRef.value?.focus()
})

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
  school.loadSchools()
  if (mockMode.value) {
    fillMockCredentials()
  } else {
    username.value = ''
    password.value = ''
  }
}

function handleLogin() {
  return submitCredentials({
    username: username.value,
    password: password.value,
    policyConsent: policyConsent.value,
    campusCredentialConsent: campusCredentialConsent.value
  })
}
</script>

<template>
  <main class="login-page">
    <section class="login-visual">
      <LingnanScene class="login-visual__scene" time="dusk" />
      <div class="login-visual__top">
        <img src="/favicon.svg" alt="" width="34" height="34" />
        <span class="display-serif">{{ t('loginPage.title') }}</span>
      </div>
      <p class="login-visual__headline display-serif">{{ t('loginPage.heroTitle') }}</p>
      <p class="login-visual__lead">{{ t('loginPage.heroSubtitle') }}</p>
    </section>

    <section class="login-panel" aria-labelledby="login-title">
      <div class="login-panel__top">
        <h1 id="login-title" class="display-serif">{{ t('loginPage.submit') }}</h1>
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
          <LoginSchoolPicker v-if="showSchoolPicker" ref="schoolPickerRef" :picker="school" />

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
            <i18n-t keypath="loginPage.policyConsentLabel" tag="span" scope="global">
              <template #agreement><router-link to="/agreement">{{ t('loginPage.agreementLink') }}</router-link></template>
              <template #privacy><router-link to="/policy/privacy">{{ t('loginPage.privacyLink') }}</router-link></template>
            </i18n-t>
          </label>

          <label class="login-consent">
            <input v-model="campusCredentialConsent" type="checkbox" />
            <span>{{ t('loginPage.campusConsentLabel') }}</span>
          </label>

          <button type="submit" class="login-submit" :disabled="submitting">
            {{ submitting ? t('loginPage.loading') : t('loginPage.submit') }}
          </button>
          <div v-if="showImportHint" class="login-panel__notice" role="status">{{ t('loginPage.school.importHint') }}</div>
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
        <!-- The form's consent row already links both documents. -->
        <p v-if="isDemoSite">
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
  display: grid;
  min-height: 100vh;
  grid-template-columns: minmax(0, 1fr) minmax(420px, 540px);
  background: var(--c-surface);
}

.login-visual {
  position: sticky;
  top: 0;
  height: 100vh;
  overflow: hidden;
  padding: 48px clamp(32px, 5vw, 76px);
  color: #FFF6E8;
}

.login-visual__scene {
  --street-height: clamp(110px, 12vw, 190px);
  --water-height: clamp(90px, 17vh, 170px);
  --temple-x: 50%;
  --rams-x: 5%;
  --tower-x: 85%;
  --sun-x: 61%;
  --sun-y: 38%;
  --sun-size: clamp(90px, 11vw, 160px);
}

.login-visual__top,
.login-visual__headline,
.login-visual__lead { position: relative; }

.login-visual__top { display: flex; align-items: center; gap: 12px; font-size: 21px; }
.login-visual__top img { border-radius: 8px; }

.login-visual__headline {
  margin: clamp(32px, 7vh, 72px) 0 0;
  font-size: clamp(44px, 5.4vw, 82px);
  line-height: 1.26;
  white-space: pre-line;
}

.login-visual__headline:lang(en),
.login-visual__headline:lang(ja),
.login-visual__headline:lang(ko) { font-size: clamp(38px, 4.4vw, 66px); }
.login-visual__lead { max-width: 26em; margin: 18px 0 0; font-size: 18px; line-height: 1.6; }

.login-panel__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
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
  padding: 48px clamp(28px, 5vw, 80px);
}

.login-panel h1 { margin: 0; color: var(--c-text-1); font-size: 34px; line-height: 1.3; }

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
  min-height: 50px;
  padding: 0 14px;
  border: 1px solid color-mix(in srgb, var(--c-text-2) 48%, var(--c-surface));
  border-radius: var(--radius-control);
  background: var(--c-surface);
  color: var(--c-text-1);
  font-size: 16px;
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
  font-size: 12px;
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
  background: #FFFFFF;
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

@media (max-width: 900px) {
  .login-page { grid-template-columns: minmax(0, 1fr); align-content: start; }

  .login-visual {
    position: relative;
    height: 396px;
    padding: 22px 22px 0;
  }

  .login-visual__scene {
    --street-height: 82px;
    --water-height: 46px;
    --temple-x: 46%;
    --rams-x: -4%;
    --tower-x: 88%;
    --sun-x: 70%;
    --sun-y: 49%;
    --sun-size: 50px;
  }

  .login-visual__top { font-size: 17px; }
  .login-visual__top img { width: 28px; height: 28px; }
  .login-visual__headline,
  .login-visual__headline:lang(en),
  .login-visual__headline:lang(ja),
  .login-visual__headline:lang(ko) { margin-top: 20px; font-size: 38px; }
  .login-visual__headline:lang(en),
  .login-visual__headline:lang(ja),
  .login-visual__headline:lang(ko) { font-size: 31px; }
  /* Stay clear of Canton Tower on the right. */
  .login-visual__lead { max-width: min(26em, calc(100% - 96px)); margin-top: 6px; font-size: 14px; }
  .login-panel { justify-content: flex-start; padding: 26px 20px calc(36px + env(safe-area-inset-bottom, 0px)); }
  .login-panel h1 { font-size: 28px; }
}
</style>
