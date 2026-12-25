<script setup>
import { Search } from 'lucide-vue-next'

defineProps({
  placeholder: { type: String, required: true },
  action: { type: String, required: true }
})
const emit = defineEmits(['search'])
const keyword = defineModel({ type: String, default: '' })
</script>

<template>
  <form class="search-bar" role="search" @submit.prevent="emit('search')">
    <label class="search-bar__field">
      <Search :size="18" aria-hidden="true" />
      <input v-model="keyword" type="search" enterkeyhint="search" :placeholder="placeholder" :aria-label="placeholder" />
    </label>
    <button type="submit" class="ui-btn-primary search-bar__submit">{{ action }}</button>
  </form>
</template>

<style scoped>
.search-bar { display: flex; gap: 10px; padding: 16px; }

.search-bar__field {
  display: flex;
  min-width: 0;
  flex: 1;
  align-items: center;
  gap: 10px;
  padding: 0 14px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-control);
  background: var(--c-surface);
  color: var(--c-text-2);
}

.search-bar__field:focus-within { border-color: var(--c-primary); box-shadow: 0 0 0 3px color-mix(in srgb, var(--c-primary) 18%, transparent); }
.search-bar__field input { min-width: 0; min-height: 44px; flex: 1; border: 0; background: none; color: var(--c-text-1); font-size: 15px; outline: none; }
.search-bar__field input::-webkit-search-cancel-button { display: none; }
.search-bar__submit { flex: none; padding: 0 20px; border: 0; cursor: pointer; }
</style>
