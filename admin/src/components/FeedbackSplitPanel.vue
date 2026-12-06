<script setup>
import { ref, computed, watch } from 'vue'

const props = defineProps({
  items: { type: Array, required: true },
  loading: { type: Boolean, default: false },
  submitting: { type: Boolean, default: false },
  replyDrafts: { type: Object, required: true },
  formatDate: { type: Function, required: true },
  statusLabel: { type: Function, required: true }
})

const emit = defineEmits(['reply', 'update-draft'])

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
    当前筛选条件下暂无用户反馈
  </div>

  <div v-else class="split-pane">
    <div class="split-queue" role="listbox" aria-label="反馈工单列表">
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
            <span class="queue-row__mod">{{ item.type || '常规反馈' }}</span>
          </div>
          <span class="tabular-num queue-row__time">{{ formatDate(item.createTime) }}</span>
        </div>
        <p class="queue-row__title">{{ item.content }}</p>
        <p class="queue-row__meta">
          <span>提交人：{{ item.username }}</span>
          <span v-if="item.contact">{{ item.contact }}</span>
        </p>
      </button>
    </div>

    <aside v-if="activeItem" class="split-drawer" aria-label="反馈工单详情">
      <header class="drawer-head">
        <div>
          <p class="drawer-eyebrow tabular-num">TICKET #{{ activeItem.id }}</p>
          <h2 class="editorial-serif drawer-title">{{ activeItem.type || '常规反馈' }}</h2>
        </div>
        <span class="badge" :class="statusLabel(activeItem.status).cls">
          {{ statusLabel(activeItem.status).text }}
        </span>
      </header>

      <dl class="drawer-meta">
        <div>
          <dt>提交人</dt>
          <dd>{{ activeItem.username }}</dd>
        </div>
        <div>
          <dt>提交时间</dt>
          <dd class="tabular-num">{{ formatDate(activeItem.createTime) }}</dd>
        </div>
        <div v-if="activeItem.contact" class="drawer-meta__wide">
          <dt>联系方式</dt>
          <dd>{{ activeItem.contact }}</dd>
        </div>
      </dl>

      <div class="drawer-section">
        <p class="drawer-label">反馈正文</p>
        <p class="drawer-content">{{ activeItem.content }}</p>
      </div>

      <div v-if="activeItem.replyContent" class="drawer-result">
        <p class="drawer-label">官方回复（{{ activeItem.handlerUsername || '管理员' }}）</p>
        <p class="drawer-content">{{ activeItem.replyContent }}</p>
      </div>

      <div v-else class="drawer-actions">
        <label class="drawer-field">
          <span class="drawer-label">回复内容</span>
          <textarea
            :value="replyDrafts[activeItem.id] || ''"
            rows="4"
            class="drawer-textarea"
            placeholder="输入回复内容，提交后将自动发送站内通知"
            @input="onDraftInput"
          />
        </label>
        <button
          type="button"
          class="btn-primary"
          :disabled="submitting"
          @click="emit('reply', activeItem.id)"
        >
          回复并标记解决
        </button>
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
  letter-spacing: 0.06em;
  color: var(--c-primary-ink);
}

.drawer-title {
  margin: 0;
  font-size: 18px;
  color: var(--c-text-1);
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

.drawer-meta__wide {
  grid-column: 1 / -1;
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

.btn-primary {
  min-height: 40px;
  padding: 0 18px;
  border: 0;
  border-radius: var(--radius-control);
  background: var(--c-primary);
  color: var(--c-on-primary);
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}

.btn-primary:disabled {
  opacity: 0.55;
  cursor: not-allowed;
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

.badge--primary,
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
