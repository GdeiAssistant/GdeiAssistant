<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { Eye, EyeOff } from 'lucide-vue-next'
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
    <section class="admin-panel" aria-labelledby="admin-login-title">
      <div class="admin-panel__inner">
        <header class="admin-panel__head">
          <img src="/favicon.svg" alt="" width="44" height="44" />
          <h1 id="admin-login-title" class="editorial-serif">广东二师助手运营后台</h1>
          <p class="admin-panel__desc">仅限管理员账号登录，所有操作都会记入审计日志。</p>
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
            {{ loading ? '正在验证权限…' : '登录' }}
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
  place-items: center;
  padding: 40px 20px;
  background: var(--c-bg);
}

.admin-panel {
  width: 100%;
  max-width: 440px;
  padding: 40px 36px;
  border-radius: var(--radius-card);
  background: var(--c-surface);
}

.admin-panel__inner {
  width: 100%;
}

.admin-panel__head img {
  border-radius: 10px;
}

.admin-panel__head h1 {
  margin: 18px 0 0;
  font-size: 26px;
  line-height: 1.4;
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
</style>
