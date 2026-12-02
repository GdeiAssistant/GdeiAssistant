<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import {
  LayoutDashboard,
  Flag,
  MessageSquareText,
  Megaphone,
  FileClock,
  UserX,
  LogOut,
  Menu,
  X,
  Sun,
  Moon,
  RefreshCw,
  ShieldCheck
} from 'lucide-vue-next'
import {
  clearAdminToken,
  logoutAdmin,
  fetchAdminMe,
  fetchDashboard,
  fetchAnnouncements,
  createAnnouncement,
  fetchFeedbackList,
  replyFeedback,
  fetchReportList,
  handleReport,
  fetchAuditLogs,
  fetchSanctions,
  sanctionUser,
  unsanctionUser
} from '../api/admin'

const router = useRouter()
const activeTab = ref('dashboard')
const mobileMenuOpen = ref(false)
const loading = ref(false)
const submitting = ref(false)

const profile = ref({ username: '', roles: [] })
const summary = ref({ pendingReports: 0, pendingFeedback: 0 })
const announcements = ref([])
const feedbacks = ref([])
const reports = ref([])
const sanctions = ref([])
const auditLogs = ref([])

const feedbackFilter = ref('')
const reportFilter = ref(0)
const pageStart = ref(0)
const PAGE_SIZE = 20
const toast = ref({ text: '', type: 'success' })

const announcementForm = ref({ title: '', content: '' })
const sanctionForm = ref({ username: '', sanctionType: 'BAN', reason: '' })
const replyDrafts = ref({})
const reportActions = ref({})

// 与主站四端一致的主题色与亮暗模式
const THEME_KEY = 'gdei_admin_theme'
const ACCENT_KEY = 'gdei_admin_accent'
const theme = ref(localStorage.getItem(THEME_KEY) || 'light')
const accent = ref(localStorage.getItem(ACCENT_KEY) || 'banyan')

const accents = [
  { id: 'banyan', label: '榕荫绿', hex: '#0E7C61' },
  { id: 'kapok', label: '木棉红', hex: '#B54B24' },
  { id: 'haizhu', label: '海珠蓝', hex: '#1D4ED8' },
  { id: 'bauhinia', label: '紫荆紫', hex: '#6D28D9' }
]

const tabs = [
  { id: 'dashboard', label: '运营概览', icon: LayoutDashboard },
  { id: 'reports', label: '内容举报', icon: Flag },
  { id: 'feedback', label: '反馈工单', icon: MessageSquareText },
  { id: 'announcements', label: '全站公告', icon: Megaphone },
  { id: 'users', label: '用户治理', icon: UserX },
  { id: 'audit', label: '审计日志', icon: FileClock }
]

const activeTabMeta = computed(() => tabs.find((t) => t.id === activeTab.value) || tabs[0])

function applyThemeAttrs() {
  document.documentElement.setAttribute('data-theme', theme.value)
  document.documentElement.setAttribute('data-accent', accent.value)
}

function toggleTheme() {
  theme.value = theme.value === 'light' ? 'dark' : 'light'
  localStorage.setItem(THEME_KEY, theme.value)
  applyThemeAttrs()
}

function selectAccent(id) {
  accent.value = id
  localStorage.setItem(ACCENT_KEY, id)
  applyThemeAttrs()
}

function showToast(text, type = 'success') {
  toast.value = { text, type }
  setTimeout(() => {
    if (toast.value.text === text) {
      toast.value = { text: '', type: 'success' }
    }
  }, 3200)
}

function formatDate(val) {
  if (!val) return '—'
  const d = new Date(val)
  if (Number.isNaN(d.getTime())) return String(val)
  return d.toLocaleString('zh-CN', { hour12: false })
}

function reportStatusLabel(status) {
  if (status === 0) return { text: '待处理', cls: 'badge--warn' }
  if (status === 1) return { text: '已处置', cls: 'badge--success' }
  return { text: '已驳回', cls: 'badge--muted' }
}

function feedbackStatusLabel(status) {
  if (status === 'RESOLVED') return { text: '已解决', cls: 'badge--success' }
  if (status === 'IN_PROGRESS') return { text: '处理中', cls: 'badge--primary' }
  if (status === 'CLOSED') return { text: '已关闭', cls: 'badge--muted' }
  return { text: '待处理', cls: 'badge--warn' }
}

async function refreshCurrentTab() {
  loading.value = true
  try {
    if (activeTab.value === 'dashboard') {
      const dash = await fetchDashboard()
      summary.value = dash.data || { pendingReports: 0, pendingFeedback: 0 }
    } else if (activeTab.value === 'announcements') {
      const res = await fetchAnnouncements(pageStart.value, PAGE_SIZE)
      announcements.value = res.data || []
    } else if (activeTab.value === 'feedback') {
      const res = await fetchFeedbackList(feedbackFilter.value, pageStart.value, PAGE_SIZE)
      feedbacks.value = res.data || []
    } else if (activeTab.value === 'reports') {
      const res = await fetchReportList(reportFilter.value, pageStart.value, PAGE_SIZE)
      reports.value = res.data || []
    } else if (activeTab.value === 'users') {
      const res = await fetchSanctions('', false, pageStart.value, PAGE_SIZE)
      sanctions.value = res.data || []
    } else if (activeTab.value === 'audit') {
      const res = await fetchAuditLogs(pageStart.value, PAGE_SIZE)
      auditLogs.value = res.data || []
    }
  } catch (err) {
    showToast(err?.message || '数据加载失败，请重试', 'error')
  } finally {
    loading.value = false
  }
}

async function switchTab(tabId) {
  activeTab.value = tabId
  pageStart.value = 0
  mobileMenuOpen.value = false
  await refreshCurrentTab()
}

async function prevPage() {
  if (pageStart.value <= 0) return
  pageStart.value = Math.max(0, pageStart.value - PAGE_SIZE)
  await refreshCurrentTab()
}

async function nextPage(currentLength) {
  if (currentLength < PAGE_SIZE) return
  pageStart.value += PAGE_SIZE
  await refreshCurrentTab()
}

async function loadInitial() {
  applyThemeAttrs()
  try {
    const me = await fetchAdminMe()
    profile.value = me.data || { username: '', roles: [] }
    await refreshCurrentTab()
  } catch {
    clearAdminToken()
    router.push('/login')
  }
}

async function submitAnnouncement() {
  if (submitting.value) return
  if (!announcementForm.value.title.trim() || !announcementForm.value.content.trim()) {
    showToast('请填写公告标题与正文', 'error')
    return
  }
  submitting.value = true
  try {
    await createAnnouncement(announcementForm.value.title.trim(), announcementForm.value.content.trim())
    announcementForm.value = { title: '', content: '' }
    showToast('全站公告已发布，并写入审计日志')
    await refreshCurrentTab()
  } catch (err) {
    showToast(err?.message || '发布失败', 'error')
  } finally {
    submitting.value = false
  }
}

async function submitFeedbackReply(id) {
  const replyContent = (replyDrafts.value[id] || '').trim()
  if (!replyContent) {
    showToast('请先填写回复内容', 'error')
    return
  }
  submitting.value = true
  try {
    await replyFeedback(id, 'RESOLVED', replyContent)
    delete replyDrafts.value[id]
    showToast('已回复该反馈并发送站内通知')
    await refreshCurrentTab()
  } catch (err) {
    showToast(err?.message || '提交失败', 'error')
  } finally {
    submitting.value = false
  }
}

async function processReport(id, status) {
  const defaultAction = status === 1 ? '已核实并处置违规内容' : '未发现违规，已驳回'
  const actionTaken = (reportActions.value[id] || defaultAction).trim()
  const confirmMsg = status === 1
    ? `确认核实并处置举报 #${id}？（处理说明：${actionTaken}）`
    : `确认驳回举报 #${id}？`
  if (!window.confirm(confirmMsg)) return
  submitting.value = true
  try {
    await handleReport(id, status, actionTaken)
    delete reportActions.value[id]
    showToast(status === 1 ? '已标记为处置完成' : '已驳回该举报')
    await refreshCurrentTab()
  } catch (err) {
    showToast(err?.message || '处置失败', 'error')
  } finally {
    submitting.value = false
  }
}

async function logout() {
  try {
    await logoutAdmin()
  } catch {
    // 即使服务端会话已失效也继续清理本地登录态
  } finally {
    clearAdminToken()
    router.push('/login')
  }
}

async function submitSanction() {
  if (submitting.value) return
  if (!sanctionForm.value.username.trim() || !sanctionForm.value.reason.trim()) {
    showToast('请填写目标账号与处罚原因', 'error')
    return
  }
  const targetUser = sanctionForm.value.username.trim()
  const typeLabel = sanctionForm.value.sanctionType === 'BAN' ? '封禁' : '禁言'
  if (!window.confirm(`确认对账号「${targetUser}」执行${typeLabel}处罚？操作将立即生效并写入审计日志。`)) {
    return
  }
  submitting.value = true
  try {
    await sanctionUser(
      sanctionForm.value.username.trim(),
      sanctionForm.value.sanctionType,
      sanctionForm.value.reason.trim()
    )
    sanctionForm.value = { username: '', sanctionType: 'BAN', reason: '' }
    showToast('处罚已生效并写入审计日志')
    await refreshCurrentTab()
  } catch (err) {
    showToast(err?.message || '操作失败', 'error')
  } finally {
    submitting.value = false
  }
}

async function liftUserSanction(username) {
  if (!window.confirm(`确认解除账号「${username}」的当前处罚？`)) return
  submitting.value = true
  try {
    await unsanctionUser(username)
    showToast(`已解除 ${username} 的账号处罚`)
    await refreshCurrentTab()
  } catch (err) {
    showToast(err?.message || '解封失败', 'error')
  } finally {
    submitting.value = false
  }
}

onMounted(loadInitial)
</script>

<template>
  <div class="shell">
    <div
      v-if="mobileMenuOpen"
      class="shell__backdrop"
      aria-hidden="true"
      @click="mobileMenuOpen = false"
    />

    <aside class="sidebar" :class="{ 'sidebar--open': mobileMenuOpen }" aria-label="管理后台导航">
      <div class="sidebar__brand">
        <span class="sidebar__mark"><ShieldCheck :size="20" /></span>
        <div>
          <strong class="editorial-serif">广东二师助手</strong>
          <span>运营管理控制台</span>
        </div>
        <button type="button" class="sidebar__close" aria-label="关闭导航" @click="mobileMenuOpen = false">
          <X :size="18" />
        </button>
      </div>

      <nav class="sidebar__nav">
        <button
          v-for="tab in tabs"
          :key="tab.id"
          type="button"
          class="sidebar__item"
          :class="{ 'sidebar__item--active': activeTab === tab.id }"
          :aria-current="activeTab === tab.id ? 'page' : undefined"
          @click="switchTab(tab.id)"
        >
          <component :is="tab.icon" :size="18" aria-hidden="true" />
          <span>{{ tab.label }}</span>
        </button>
      </nav>

      <div class="sidebar__footer">
        <div class="theme-bar">
          <div class="accent-dots" role="group" aria-label="校园主题色">
            <button
              v-for="a in accents"
              :key="a.id"
              type="button"
              class="accent-dot"
              :class="{ 'accent-dot--active': accent === a.id }"
              :title="a.label"
              :aria-label="a.label"
              :style="{ backgroundColor: a.hex }"
              @click="selectAccent(a.id)"
            />
          </div>
          <button
            type="button"
            class="theme-toggle"
            :aria-label="theme === 'light' ? '切换深色模式' : '切换浅色模式'"
            @click="toggleTheme"
          >
            <Moon v-if="theme === 'light'" :size="16" />
            <Sun v-else :size="16" />
          </button>
        </div>

        <div class="user-card">
          <div class="user-card__info">
            <strong>{{ profile.username || '管理员' }}</strong>
            <span>{{ (profile.roles || []).join(' · ') || 'ADMIN' }}</span>
          </div>
          <button type="button" class="user-card__logout" title="退出登录" aria-label="退出登录" @click="logout">
            <LogOut :size="16" />
          </button>
        </div>
      </div>
    </aside>

    <div class="workspace">
      <header class="topbar">
        <div class="topbar__left">
          <button type="button" class="topbar__menu" aria-label="打开菜单" @click="mobileMenuOpen = true">
            <Menu :size="20" />
          </button>
          <div>
            <h1 class="editorial-serif">{{ activeTabMeta.label }}</h1>
          </div>
        </div>
        <button type="button" class="btn-ghost" :disabled="loading" @click="refreshCurrentTab">
          <RefreshCw :size="15" :class="{ 'is-spinning': loading }" />
          <span>刷新</span>
        </button>
      </header>

      <main class="main">
        <div
          v-if="toast.text"
          class="toast-banner"
          :class="toast.type === 'error' ? 'toast-banner--error' : 'toast-banner--success'"
          role="status"
        >
          {{ toast.text }}
        </div>

        <!-- 运营概览 -->
        <section v-if="activeTab === 'dashboard'" class="section">
          <div class="metrics">
            <button type="button" class="metric-card" @click="switchTab('reports')">
              <span class="metric-card__label">待处理内容举报</span>
              <strong class="metric-card__value editorial-serif tabular-num">{{ summary.pendingReports }}</strong>
              <span class="metric-card__hint">点击进入举报处置队列</span>
            </button>
            <button type="button" class="metric-card" @click="switchTab('feedback')">
              <span class="metric-card__label">待处理用户反馈</span>
              <strong class="metric-card__value editorial-serif tabular-num">{{ summary.pendingFeedback }}</strong>
              <span class="metric-card__hint">点击查看并回复站内反馈</span>
            </button>
          </div>
        </section>

        <!-- 内容举报队列 -->
        <section v-if="activeTab === 'reports'" class="section">
          <div class="toolbar">
            <span class="toolbar__count">共 <strong class="tabular-num">{{ reports.length }}</strong> 条记录</span>
            <select v-model="reportFilter" class="select" @change="refreshCurrentTab">
              <option :value="0">仅看待处理</option>
              <option :value="1">已处置</option>
              <option :value="2">已驳回</option>
              <option value="">全部状态</option>
            </select>
          </div>

          <div v-if="!loading && !reports.length" class="empty-state">
            当前筛选条件下暂无举报记录
          </div>

          <div class="ledger">
            <article v-for="item in reports" :key="item.id" class="ledger-row">
              <div class="ledger-row__head">
                <div class="ledger-row__meta">
                  <span class="badge" :class="reportStatusLabel(item.status).cls">
                    {{ reportStatusLabel(item.status).text }}
                  </span>
                  <span class="tabular-num">#{{ item.id }}</span>
                  <span>模块：{{ item.module }}</span>
                  <span class="tabular-num">目标 ID：{{ item.targetId }}</span>
                </div>
                <span class="ledger-row__time tabular-num">{{ formatDate(item.createdAt) }}</span>
              </div>

              <p class="ledger-row__body">
                <strong>举报原因：</strong>{{ item.reason }}
                <span v-if="item.detail" class="ledger-row__detail">—— {{ item.detail }}</span>
              </p>
              <p class="ledger-row__sub">举报人：{{ item.reporterUsername }}</p>

              <div v-if="item.status === 0" class="ledger-row__actions">
                <input
                  v-model="reportActions[item.id]"
                  type="text"
                  class="input"
                  placeholder="填写处置说明（留空将使用默认说明）"
                />
                <button type="button" class="btn-primary" :disabled="submitting" @click="processReport(item.id, 1)">
                  核实处置
                </button>
                <button type="button" class="btn-ghost" :disabled="submitting" @click="processReport(item.id, 2)">
                  驳回
                </button>
              </div>
              <p v-else class="ledger-row__result">
                处置结果：{{ item.actionTaken }}（处理人：{{ item.handlerUsername || '—' }}）
              </p>
            </article>
          </div>
        </section>

        <!-- 反馈工单 -->
        <section v-if="activeTab === 'feedback'" class="section">
          <div class="toolbar">
            <span class="toolbar__count">共 <strong class="tabular-num">{{ feedbacks.length }}</strong> 条工单</span>
            <select v-model="feedbackFilter" class="select" @change="refreshCurrentTab">
              <option value="">全部状态</option>
              <option value="PENDING">待处理</option>
              <option value="RESOLVED">已解决</option>
            </select>
          </div>

          <div v-if="!loading && !feedbacks.length" class="empty-state">
            当前筛选条件下暂无用户反馈
          </div>

          <div class="ledger">
            <article v-for="item in feedbacks" :key="item.id" class="ledger-row">
              <div class="ledger-row__head">
                <div class="ledger-row__meta">
                  <span class="badge" :class="feedbackStatusLabel(item.status).cls">
                    {{ feedbackStatusLabel(item.status).text }}
                  </span>
                  <span class="tabular-num">#{{ item.id }}</span>
                  <span>{{ item.type || '常规反馈' }}</span>
                  <span>提交人：{{ item.username }}</span>
                </div>
                <span class="ledger-row__time tabular-num">{{ formatDate(item.createTime) }}</span>
              </div>

              <p class="ledger-row__body">{{ item.content }}</p>
              <p v-if="item.contact" class="ledger-row__sub">联系方式：{{ item.contact }}</p>

              <p v-if="item.replyContent" class="ledger-row__result">
                官方回复：{{ item.replyContent }}（{{ item.handlerUsername || '管理员' }}）
              </p>
              <div v-else class="ledger-row__actions">
                <input
                  v-model="replyDrafts[item.id]"
                  type="text"
                  class="input"
                  placeholder="输入回复内容，提交后将自动发送站内通知给用户"
                />
                <button type="button" class="btn-primary" :disabled="submitting" @click="submitFeedbackReply(item.id)">
                  回复并标记解决
                </button>
              </div>
            </article>
          </div>
        </section>

        <!-- 全站公告 -->
        <section v-if="activeTab === 'announcements'" class="section">
          <form class="composer" @submit.prevent="submitAnnouncement">
            <h2 class="editorial-serif">发布全站公告</h2>
            <input
              v-model="announcementForm.title"
              type="text"
              class="input"
              maxlength="100"
              placeholder="公告标题（例如：系统维护通知）"
            />
            <textarea
              v-model="announcementForm.content"
              rows="4"
              class="textarea"
              placeholder="输入公告正文内容…"
            />
            <div class="composer__foot">
              <span>发布后将立即在学生端展示并记录操作审计</span>
              <button type="submit" class="btn-primary" :disabled="submitting">
                {{ submitting ? '发布中…' : '发布全站公告' }}
              </button>
            </div>
          </form>

          <div class="ledger" style="margin-top: 20px;">
            <article v-for="item in announcements" :key="item.id" class="ledger-row">
              <div class="ledger-row__head">
                <strong class="ledger-row__title">{{ item.title }}</strong>
                <span class="ledger-row__time tabular-num">{{ formatDate(item.publishTime) }}</span>
              </div>
              <p class="ledger-row__body">{{ item.content }}</p>
            </article>
          </div>
        </section>

        <!-- 用户治理 -->
        <section v-if="activeTab === 'users'" class="section">
          <form class="composer" @submit.prevent="submitSanction">
            <h2 class="editorial-serif">账号封禁与禁言治理</h2>
            <div class="ledger-row__actions" style="margin-top: 0;">
              <input
                v-model="sanctionForm.username"
                type="text"
                class="input"
                maxlength="24"
                placeholder="目标校园账号（username）"
              />
              <select v-model="sanctionForm.sanctionType" class="select">
                <option value="BAN">封禁（禁止登录）</option>
                <option value="MUTE">禁言（限制互动）</option>
              </select>
            </div>
            <input
              v-model="sanctionForm.reason"
              type="text"
              class="input"
              maxlength="255"
              placeholder="填写违规处罚原因…"
            />
            <div class="composer__foot">
              <span>封禁后目标账号将立即在接口鉴权层失效</span>
              <button type="submit" class="btn-primary" :disabled="submitting">
                {{ submitting ? '提交中…' : '执行处罚' }}
              </button>
            </div>
          </form>

          <div class="ledger" style="margin-top: 20px;">
            <div v-if="!loading && !sanctions.length" class="empty-state" style="border: 0;">
              暂无账号处罚记录
            </div>
            <article v-for="item in sanctions" :key="item.id" class="ledger-row">
              <div class="ledger-row__head">
                <div class="ledger-row__meta">
                  <span class="badge" :class="item.active ? 'badge--warn' : 'badge--muted'">
                    {{ item.active ? '生效中' : '已解除' }}
                  </span>
                  <span class="badge badge--primary">{{ item.sanctionType }}</span>
                  <strong>{{ item.username }}</strong>
                </div>
                <span class="ledger-row__time tabular-num">{{ formatDate(item.createdAt) }}</span>
              </div>
              <p class="ledger-row__body">原因：{{ item.reason }}</p>
              <div class="ledger-row__head" style="margin-top: 8px;">
                <span class="ledger-row__sub">操作人：{{ item.operatorUsername }}</span>
                <button
                  v-if="item.active"
                  type="button"
                  class="btn-ghost"
                  :disabled="submitting"
                  @click="liftUserSanction(item.username)"
                >
                  解除处罚
                </button>
              </div>
            </article>
          </div>
        </section>

        <!-- 审计日志 -->
        <section v-if="activeTab === 'audit'" class="section">
          <div v-if="!loading && !auditLogs.length" class="empty-state">
            暂无管理员操作审计日志
          </div>

          <div class="ledger">
            <article v-for="log in auditLogs" :key="log.id" class="ledger-row">
              <div class="ledger-row__head">
                <div class="ledger-row__meta">
                  <span class="badge badge--primary">{{ log.action }}</span>
                  <span>模块：{{ log.targetModule }}</span>
                  <span v-if="log.targetId" class="tabular-num">目标：{{ log.targetId }}</span>
                </div>
                <span class="ledger-row__time tabular-num">{{ formatDate(log.createdAt) }}</span>
              </div>
              <p class="ledger-row__sub">
                操作人：<strong>{{ log.operatorUsername }}</strong>
                <span v-if="log.ipAddress" class="tabular-num"> · IP：{{ log.ipAddress }}</span>
                <span v-if="log.reason"> · 备注：{{ log.reason }}</span>
              </p>
            </article>
          </div>
        </section>

        <!-- 列表通用翻页条 -->
        <nav v-if="activeTab !== 'dashboard'" class="pager" aria-label="分页导航">
          <button type="button" class="btn-ghost" :disabled="loading || pageStart === 0" @click="prevPage">
            上一页
          </button>
          <span class="pager__info tabular-num">第 {{ Math.floor(pageStart / PAGE_SIZE) + 1 }} 页</span>
          <button
            type="button"
            class="btn-ghost"
            :disabled="loading || (activeTab === 'reports' ? reports.length : activeTab === 'feedback' ? feedbacks.length : activeTab === 'announcements' ? announcements.length : activeTab === 'users' ? sanctions.length : auditLogs.length) < PAGE_SIZE"
            @click="nextPage(activeTab === 'reports' ? reports.length : activeTab === 'feedback' ? feedbacks.length : activeTab === 'announcements' ? announcements.length : activeTab === 'users' ? sanctions.length : auditLogs.length)"
          >
            下一页
          </button>
        </nav>
      </main>
    </div>
  </div>
</template>

<style scoped>
.shell {
  display: grid;
  grid-template-columns: 248px minmax(0, 1fr);
  min-height: 100vh;
}

.shell__backdrop {
  display: none;
}

.sidebar {
  display: flex;
  flex-direction: column;
  padding: 20px 14px;
  border-right: 1px solid var(--c-border);
  background: var(--c-surface);
}

.sidebar__brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 10px 18px;
  border-bottom: 1px solid var(--c-divider);
}

.sidebar__mark {
  display: inline-flex;
  width: 34px;
  height: 34px;
  align-items: center;
  justify-content: center;
  border-radius: 9px;
  background: var(--c-primary-soft);
  color: var(--c-primary-ink);
  flex-shrink: 0;
}

.sidebar__brand strong {
  display: block;
  font-size: 16px;
  color: var(--c-text-1);
}

.sidebar__brand span {
  display: block;
  font-size: 12px;
  color: var(--c-text-3);
}

.sidebar__close {
  display: none;
  margin-left: auto;
  border: 0;
  background: transparent;
  color: var(--c-text-2);
  cursor: pointer;
}

.sidebar__nav {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 16px;
}

.sidebar__item {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 42px;
  padding: 0 12px;
  border: 0;
  border-radius: var(--radius-control);
  background: transparent;
  color: var(--c-text-2);
  font-size: var(--ds-font-callout);
  font-weight: 500;
  cursor: pointer;
  text-align: left;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.sidebar__item:hover {
  background: var(--c-surface-sunken);
  color: var(--c-text-1);
}

.sidebar__item--active {
  background: var(--c-primary-soft);
  color: var(--c-primary-ink);
  font-weight: 600;
}

.sidebar__footer {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding-top: 16px;
  border-top: 1px solid var(--c-divider);
}

.theme-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 6px;
}

.accent-dots {
  display: flex;
  align-items: center;
  gap: 8px;
}

.accent-dot {
  width: 16px;
  height: 16px;
  padding: 0;
  border: 2px solid transparent;
  border-radius: 999px;
  cursor: pointer;
}

.accent-dot--active {
  box-shadow: 0 0 0 2px var(--c-surface), 0 0 0 3.5px var(--c-text-1);
}

.theme-toggle {
  display: inline-flex;
  width: 30px;
  height: 30px;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--c-border);
  border-radius: 8px;
  background: var(--c-bg);
  color: var(--c-text-2);
  cursor: pointer;
}

.user-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-radius: var(--radius-control);
  background: var(--c-surface-sunken);
}

.user-card__info strong {
  display: block;
  font-size: 13px;
  color: var(--c-text-1);
}

.user-card__info span {
  display: block;
  font-size: 11px;
  color: var(--c-text-3);
}

.user-card__logout {
  display: inline-flex;
  width: 30px;
  height: 30px;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--c-text-2);
  cursor: pointer;
}

.user-card__logout:hover {
  color: var(--c-danger);
}

.workspace {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.topbar {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  height: 64px;
  align-items: center;
  justify-content: space-between;
  padding: 0 28px;
  border-bottom: 1px solid var(--c-border);
  background: color-mix(in srgb, var(--c-surface) 90%, transparent);
  backdrop-filter: blur(10px);
}

.topbar__left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.topbar__left h1 {
  margin: 0;
  font-size: 20px;
  color: var(--c-text-1);
}

.topbar__menu {
  display: none;
  width: 36px;
  height: 36px;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--c-border);
  border-radius: 8px;
  background: var(--c-surface);
  cursor: pointer;
}

.main {
  max-width: 1020px;
  width: 100%;
  margin: 0 auto;
  padding: 28px;
}

.toast-banner {
  margin-bottom: 18px;
  padding: 10px 14px;
  border-radius: var(--radius-control);
  font-size: var(--ds-font-callout);
  font-weight: 500;
}

.toast-banner--success {
  background: var(--c-success-soft);
  color: var(--c-success-ink);
}

.toast-banner--error {
  background: var(--c-danger-soft);
  color: var(--c-danger-ink);
}

.metrics {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: 16px;
}

.metric-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  padding: 22px 24px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-surface);
  text-align: left;
  cursor: pointer;
  transition: border-color 0.15s ease;
}

.metric-card:hover {
  border-color: var(--c-primary);
}

.metric-card__label {
  font-size: var(--ds-font-callout);
  color: var(--c-text-2);
}

.metric-card__value {
  margin: 10px 0 6px;
  font-size: 36px;
  line-height: 1.1;
  color: var(--c-primary-ink);
}

.metric-card__hint {
  font-size: var(--ds-font-caption);
  color: var(--c-text-3);
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.toolbar__count {
  font-size: var(--ds-font-callout);
  color: var(--c-text-2);
}

.select {
  height: 36px;
  padding: 0 12px;
  border: 1px solid var(--c-border);
  border-radius: 8px;
  background: var(--c-surface);
  font-size: var(--ds-font-callout);
}

.ledger {
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-surface);
  overflow: hidden;
}

.ledger-row {
  padding: 18px 20px;
}

.ledger-row + .ledger-row {
  border-top: 1px solid var(--c-divider);
}

.ledger-row__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.ledger-row__meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 13px;
  color: var(--c-text-2);
}

.ledger-row__title {
  font-size: var(--ds-font-headline);
  color: var(--c-text-1);
}

.ledger-row__time {
  font-size: 12px;
  color: var(--c-text-3);
}

.ledger-row__body {
  margin: 10px 0 0;
  color: var(--c-text-1);
}

.ledger-row__detail {
  color: var(--c-text-2);
}

.ledger-row__sub {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--c-text-3);
}

.ledger-row__result {
  margin: 10px 0 0;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--c-surface-sunken);
  font-size: 13px;
  color: var(--c-primary-ink);
}

.ledger-row__actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
  flex-wrap: wrap;
}

.badge {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
}

.badge--warn {
  background: var(--c-warning-soft);
  color: var(--c-warning-ink);
}

.badge--success {
  background: var(--c-success-soft);
  color: var(--c-success-ink);
}

.badge--primary {
  background: var(--c-primary-soft);
  color: var(--c-primary-ink);
}

.badge--muted {
  background: var(--c-surface-sunken);
  color: var(--c-text-3);
}

.composer {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 20px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-surface);
}

.composer h2 {
  margin: 0;
  font-size: var(--ds-font-headline);
}

.composer__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-size: 12px;
  color: var(--c-text-3);
}

.input,
.textarea {
  flex: 1;
  min-width: 200px;
  padding: 9px 12px;
  border: 1px solid var(--c-border);
  border-radius: 8px;
  background: var(--c-bg);
  font-size: var(--ds-font-callout);
}

.input:focus,
.textarea:focus {
  outline: none;
  border-color: var(--c-primary);
  background: var(--c-surface);
}

.btn-primary {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 36px;
  padding: 0 16px;
  border: 0;
  border-radius: 8px;
  background: var(--c-primary);
  color: var(--c-on-primary);
  font-size: var(--ds-font-callout);
  font-weight: 600;
  cursor: pointer;
}

.btn-primary:hover:not(:disabled) {
  background: var(--c-primary-hover);
}

.btn-ghost {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 36px;
  padding: 0 14px;
  border: 1px solid var(--c-border);
  border-radius: 8px;
  background: var(--c-surface);
  color: var(--c-text-2);
  font-size: var(--ds-font-callout);
  cursor: pointer;
}

.btn-ghost:hover:not(:disabled) {
  color: var(--c-text-1);
  border-color: var(--c-text-3);
}

.btn-primary:disabled,
.btn-ghost:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.empty-state {
  padding: 48px 20px;
  border: 1px dashed var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-surface);
  color: var(--c-text-3);
  text-align: center;
  font-size: var(--ds-font-callout);
}

.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 18px;
}

.pager__info {
  font-size: 13px;
  color: var(--c-text-2);
}

.is-spinning {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1023px) {
  .shell {
    grid-template-columns: 1fr;
  }

  .shell__backdrop {
    position: fixed;
    inset: 0;
    z-index: 40;
    display: block;
    background: var(--c-scrim);
  }

  .sidebar {
    position: fixed;
    top: 0;
    bottom: 0;
    left: 0;
    z-index: 50;
    width: 260px;
    transform: translateX(-100%);
    transition: transform 0.2s ease;
  }

  .sidebar--open {
    transform: translateX(0);
  }

  .sidebar__close,
  .topbar__menu {
    display: inline-flex;
  }

  .topbar,
  .main {
    padding-left: 16px;
    padding-right: 16px;
  }
}
</style>
