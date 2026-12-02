<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { Eye, EyeOff, ShieldCheck } from 'lucide-vue-next'
import { loginAdmin, setAdminToken, clearAdminToken, fetchAdminMe } from '../api/admin'

const router = useRouter()
const username = ref('')
const password = ref('')
const showPassword = ref(false)
const loading = ref(false)
const error = ref('')

async function handleSubmit() {
  if (loading.value) return
  if (!username.value.trim() || !password.value.trim()) {
    error.value = '请输入管理员账号与密码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const res = await loginAdmin(username.value.trim(), password.value)
    if (!res?.success || !res?.data?.token) {
      throw new Error(res?.message || '登录失败，请核对账号与密码')
    }
    setAdminToken(res.data.token)
    await fetchAdminMe()
    router.push('/')
  } catch (err) {
    clearAdminToken()
    error.value = err?.message || '当前账号无管理后台访问权限'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="admin-login">
    <section class="admin-visual" aria-hidden="true">
      <div class="admin-visual__top">
        <span class="admin-visual__mark">
          <ShieldCheck :size="22" />
        </span>
        <span class="admin-visual__edition">岭南书院版 · 运营控制台</span>
      </div>

      <div class="admin-visual__copy">
        <p class="admin-visual__kicker">GdeiAssistant Governance</p>
        <h2 class="editorial-serif">校园秩序与服务治理中心</h2>
        <p class="admin-visual__sub">
          统一承载内容举报处置、用户反馈回复、全站公告发布与管理员操作审计。
        </p>
      </div>

      <svg class="admin-visual__grid" viewBox="0 0 400 400" preserveAspectRatio="none" focusable="false">
        <defs>
          <pattern id="admin-grid" width="40" height="40" patternUnits="userSpaceOnUse">
            <path d="M40 0H0V40" fill="none" stroke="currentColor" stroke-width="1" />
          </pattern>
        </defs>
        <rect width="400" height="400" fill="url(#admin-grid)" />
      </svg>
    </section>

    <section class="admin-panel" aria-labelledby="admin-login-title">
      <div class="admin-panel__inner">
        <header class="admin-panel__head">
          <p class="admin-panel__eyebrow">受控管理入口</p>
          <h1 id="admin-login-title" class="editorial-serif">登录运营管理后台</h1>
          <p class="admin-panel__desc">仅限已授予管理员角色的校园账号登录，所有写操作均会写入审计日志。</p>
        </header>

        <form class="admin-form" @submit.prevent="handleSubmit">
          <label class="admin-field">
            <span>管理员账号</span>
            <input
              v-model="username"
              type="text"
              maxlength="24"
              autocomplete="username"
              placeholder="请输入校园网账号"
            />
          </label>

          <label class="admin-field">
            <span>密码</span>
            <div class="admin-password-wrap">
              <input
                v-model="password"
                :type="showPassword ? 'text' : 'password'"
                maxlength="35"
                autocomplete="current-password"
                placeholder="请输入登录密码"
              />
              <button
                type="button"
                class="admin-password-toggle"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                @click="showPassword = !showPassword"
              >
                <EyeOff v-if="showPassword" :size="18" aria-hidden="true" />
                <Eye v-else :size="18" aria-hidden="true" />
              </button>
            </div>
          </label>

          <p v-if="error" class="admin-form__error" role="alert">{{ error }}</p>

          <button type="submit" class="admin-submit" :disabled="loading">
            {{ loading ? '正在验证权限…' : '验证并进入控制台' }}
          </button>
        </form>
      </div>
    </section>
  </main>
</template>

<style scoped>
.admin-login {
  display: grid;
  min-height: 100vh;
  grid-template-columns: minmax(0, 1fr) minmax(380px, 520px);
  background: var(--c-bg);
}

.admin-visual {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  overflow: hidden;
  padding: 40px 48px;
  background: var(--c-brand-deep);
  color: var(--c-on-brand-deep);
}

.admin-visual__top {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 12px;
}

.admin-visual__mark {
  display: inline-flex;
  width: 40px;
  height: 40px;
  align-items: center;
  justify-content: center;
  border-radius: 10px;
  background: rgb(255 255 255 / 14%);
}

.admin-visual__edition {
  font-size: var(--ds-font-callout);
  color: var(--c-on-band-muted);
  letter-spacing: 0.04em;
}

.admin-visual__copy {
  position: relative;
  z-index: 1;
  max-width: 440px;
}

.admin-visual__kicker {
  margin: 0 0 10px;
  font-size: var(--ds-font-caption);
  color: var(--c-on-band-muted);
  letter-spacing: 0.08em;
}

.admin-visual__copy h2 {
  margin: 0;
  font-size: 34px;
  font-weight: 700;
  line-height: 1.25;
}

.admin-visual__sub {
  margin: 14px 0 0;
  font-size: var(--ds-font-body);
  color: var(--c-on-band-muted);
  line-height: 1.7;
  text-wrap: balance;
}

.admin-visual__grid {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  color: rgb(255 255 255 / 8%);
  pointer-events: none;
}

.admin-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 32px;
  background: var(--c-surface);
  border-left: 1px solid var(--c-border);
}

.admin-panel__inner {
  width: 100%;
  max-width: 380px;
}

.admin-panel__eyebrow {
  margin: 0 0 6px;
  font-size: var(--ds-font-caption);
  font-weight: 600;
  color: var(--c-primary-ink);
}

.admin-panel__head h1 {
  margin: 0;
  font-size: var(--ds-font-title);
  color: var(--c-text-1);
}

.admin-panel__desc {
  margin: 8px 0 0;
  font-size: var(--ds-font-callout);
  color: var(--c-text-2);
  text-wrap: balance;
}

.admin-form {
  display: flex;
  flex-direction: column;
  gap: 18px;
  margin-top: 28px;
}

.admin-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.admin-field span {
  font-size: 13px;
  font-weight: 600;
  color: var(--c-text-1);
}

.admin-field input {
  width: 100%;
  height: 44px;
  padding: 0 14px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-bg);
  color: var(--c-text-1);
  transition: border-color 0.15s ease, background-color 0.15s ease;
}

.admin-field input:focus {
  outline: none;
  border-color: var(--c-primary);
  background: var(--c-surface);
}

.admin-password-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.admin-password-wrap input {
  padding-right: 44px;
}

.admin-password-toggle {
  position: absolute;
  right: 6px;
  display: inline-flex;
  width: 34px;
  height: 34px;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
}

.admin-password-toggle:hover {
  color: var(--c-text-1);
}

.admin-form__error {
  margin: 0;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--c-danger-soft);
  color: var(--c-danger-ink);
  font-size: var(--ds-font-callout);
}

.admin-submit {
  height: 46px;
  margin-top: 4px;
  border: 0;
  border-radius: var(--radius-control);
  background: var(--c-primary);
  color: var(--c-on-primary);
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.admin-submit:hover:not(:disabled) {
  background: var(--c-primary-hover);
}

.admin-submit:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

@media (max-width: 900px) {
  .admin-login {
    grid-template-columns: 1fr;
  }

  .admin-visual {
    display: none;
  }

  .admin-panel {
    border-left: 0;
  }
}
</style>
