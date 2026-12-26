<script setup>
import { ref, computed, watch } from 'vue'
import { moduleLabel, reportReasonLabel } from '../utils/labels'
import { isReportTargetMissing, reportContentText } from '../utils/reportContent'

const props = defineProps({
  items: { type: Array, required: true },
  loading: { type: Boolean, default: false },
  submitting: { type: Boolean, default: false },
  actionDrafts: { type: Object, required: true },
  formatDate: { type: Function, required: true },
  statusLabel: { type: Function, required: true }
})

const emit = defineEmits(['process', 'update-draft'])

const selectedId = ref(null)

watch(
  () => props.items,
  (list) => {
    if (!list.length) {
      selectedId.value = null
      return
    }
    if (!list.some((item) => item.id === selectedId.value)) {
      selectedId.value = list[0].id
    }
  },
  { immediate: true }
)

const activeItem = computed(
  () => props.items.find((item) => item.id === selectedId.value) || props.items[0] || null
)

function onDraftInput(event) {
  if (!activeItem.value) return
  emit('update-draft', activeItem.value.id, event.target.value)
}
</script>

<template>
  <div v-if="!loading && !items.length" class="split-empty">
    当前筛选条件下暂无举报记录
  </div>

  <div v-else class="split-pane">
    <div class="split-queue" role="listbox" aria-label="举报工单列表">
      <button
        v-for="item in items"
        :key="item.id"
        type="button"
        role="option"
        class="queue-row"
        :class="{ 'queue-row--active': activeItem?.id === item.id }"
        :aria-selected="activeItem?.id === item.id"
        @click="selectedId = item.id"
      >
        <div class="queue-row__top">
          <div class="queue-row__tags">
            <span class="badge" :class="statusLabel(item.status).cls">
              {{ statusLabel(item.status).text }}
            </span>
            <span class="tabular-num queue-row__id">#{{ item.id }}</span>
            <span class="queue-row__mod">{{ moduleLabel(item.module) }}</span>
          </div>
          <span class="tabular-num queue-row__time">{{ formatDate(item.createdAt) }}</span>
        </div>
        <p class="queue-row__title">{{ reportReasonLabel(item.reason) }}</p>
        <p class="queue-row__meta">
          <span>举报人：{{ item.reporterUsername }}</span>
          <span class="tabular-num">目标 #{{ item.targetId }}</span>
        </p>
        <p
          class="queue-row__summary"
          :class="{ 'queue-row__summary--missing': isReportTargetMissing(item) }"
        >
          {{ reportContentText(item) }}
        </p>
      </button>
    </div>

    <aside v-if="activeItem" class="split-drawer" aria-label="举报工单详情">
      <header class="drawer-head">
        <div>
          <p class="drawer-eyebrow tabular-num">举报 #{{ activeItem.id }}</p>
          <h2 class="editorial-serif drawer-title">{{ reportReasonLabel(activeItem.reason) }}</h2>
        </div>
        <span class="badge" :class="statusLabel(activeItem.status).cls">
          {{ statusLabel(activeItem.status).text }}
        </span>
      </header>

      <dl class="drawer-meta">
        <div>
          <dt>所属模块</dt>
          <dd>{{ moduleLabel(activeItem.module) }}</dd>
        </div>
        <div>
          <dt>目标编号</dt>
          <dd class="tabular-num">#{{ activeItem.targetId }}</dd>
        </div>
        <div>
          <dt>举报人</dt>
          <dd>{{ activeItem.reporterUsername }}</dd>
        </div>
        <div>
          <dt>提交时间</dt>
          <dd class="tabular-num">{{ formatDate(activeItem.createdAt) }}</dd>
        </div>
      </dl>

      <div class="drawer-section">
        <p class="drawer-label">被举报内容</p>
        <p
          class="drawer-content"
          :class="{ 'drawer-content--missing': isReportTargetMissing(activeItem) }"
        >
          {{ reportContentText(activeItem) }}
        </p>
      </div>

      <div class="drawer-section">
        <p class="drawer-label">举报说明</p>
        <p class="drawer-content">{{ activeItem.detail || '（未填写）' }}</p>
      </div>

      <div v-if="activeItem.status === 0" class="drawer-actions">
        <label class="drawer-field">
          <span class="drawer-label">处置说明</span>
          <textarea
            :value="actionDrafts[activeItem.id] || ''"
            rows="3"
            class="drawer-textarea"
            placeholder="填写处置说明（留空将使用默认说明）"
            @input="onDraftInput"
          />
        </label>
        <div class="drawer-buttons">
          <button
            type="button"
            class="btn-danger"
            :disabled="submitting"
            @click="emit('process', activeItem.id, 1)"
          >
            核实并处置
          </button>
          <button
            type="button"
            class="btn-ghost"
            :disabled="submitting"
            @click="emit('process', activeItem.id, 2)"
          >
            驳回举报
          </button>
        </div>
      </div>

      <div v-else class="drawer-result">
        <p class="drawer-label">已归档处置结果</p>
        <p class="drawer-content">
          {{ activeItem.actionTaken }}（处理人：{{ activeItem.handlerUsername || '—' }}）
        </p>
      </div>
    </aside>
  </div>
</template>

<style scoped>
.split-empty {
  padding: 48px 24px;
  text-align: center;
  border: 1px dashed var(--c-border);
  border-radius: var(--radius-card);
  color: var(--c-text-3);
  background: var(--c-surface);
}

.split-pane {
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(340px, 0.95fr);
  gap: 20px;
  align-items: start;
}

.split-queue {
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-surface);
  overflow: hidden;
}

.queue-row {
  display: block;
  width: 100%;
  padding: 14px 16px;
  border: 0;
  border-bottom: 1px solid var(--c-divider);
  border-left: 3px solid transparent;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: background-color 0.14s ease, border-color 0.14s ease;
}

.queue-row:last-child {
  border-bottom: 0;
}

.queue-row:hover {
  background: var(--c-surface-sunken);
}

.queue-row--active {
  background: color-mix(in srgb, var(--c-primary) 7%, var(--c-surface));
  border-left-color: var(--c-primary);
}

.queue-row__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
}

.queue-row__tags {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.queue-row__id,
.queue-row__mod,
.queue-row__time {
  font-size: 12px;
  color: var(--c-text-3);
}

.queue-row__title {
  margin: 7px 0 4px;
  font-size: 14px;
  font-weight: 600;
  color: var(--c-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.queue-row__meta {
  margin: 0;
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
  color: var(--c-text-2);
}

.queue-row__summary {
  margin: 6px 0 0;
  font-size: 14px;
  line-height: 1.45;
  color: var(--c-text-2);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  word-break: break-word;
}

.queue-row__summary--missing,
.drawer-content--missing {
  color: var(--c-text-3);
  font-style: italic;
}

.split-drawer {
  position: sticky;
  top: 84px;
  padding: 20px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-card);
  background: var(--c-surface);
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.drawer-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--c-divider);
}

.drawer-eyebrow {
  margin: 0 0 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--c-primary-ink);
}

.drawer-title {
  margin: 0;
  font-size: 18px;
  color: var(--c-text-1);
  line-height: 1.35;
}

.drawer-meta {
  margin: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.drawer-meta > div {
  padding: 10px 12px;
  border-radius: var(--radius-control);
  background: var(--c-surface-sunken);
  border: 1px solid var(--c-divider);
}

.drawer-meta dt {
  font-size: 12px;
  color: var(--c-text-3);
}

.drawer-meta dd {
  margin: 3px 0 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--c-text-1);
  word-break: break-word;
}

.drawer-label {
  margin: 0 0 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--c-text-2);
}

.drawer-content {
  margin: 0;
  padding: 12px 14px;
  border-radius: var(--radius-control);
  background: var(--c-bg);
  border: 1px solid var(--c-divider);
  font-size: 14px;
  color: var(--c-text-1);
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.drawer-actions {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-top: 14px;
  border-top: 1px solid var(--c-divider);
}

.drawer-field {
  display: flex;
  flex-direction: column;
}

.drawer-textarea {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-bg);
  color: var(--c-text-1);
  font-size: 14px;
  resize: vertical;
}

.drawer-buttons {
  display: flex;
  gap: 10px;
}

.btn-danger {
  flex: 1;
  min-height: 40px;
  padding: 0 16px;
  border: 0;
  border-radius: var(--radius-control);
  background: var(--c-danger);
  color: #ffffff;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}

.btn-danger:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.btn-ghost {
  min-height: 40px;
  padding: 0 14px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-surface);
  color: var(--c-text-1);
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
}

.badge {
  display: inline-flex;
  align-items: center;
  flex-shrink: 0;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}

.badge--warn {
  background: color-mix(in srgb, var(--c-warning) 15%, transparent);
  color: var(--c-warning);
}

.badge--success {
  background: color-mix(in srgb, var(--c-primary) 14%, transparent);
  color: var(--c-primary-ink);
}

.badge--muted {
  background: var(--c-surface-sunken);
  color: var(--c-text-3);
}

@media (max-width: 1079px) {
  .split-pane {
    grid-template-columns: 1fr;
  }
  .split-drawer {
    position: static;
  }
}
</style>
