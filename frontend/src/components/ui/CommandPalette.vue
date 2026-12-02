<script setup>
import { ref, computed, watch, onMounted, onUnmounted, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { DialogRoot, DialogOverlay, DialogContent, DialogPortal } from 'reka-ui'
import {
  Search, Star, Calendar, CreditCard, FileText, GraduationCap,
  BookOpen, DoorOpen, Dumbbell, PenLine, Database, ShoppingCart,
  Search as SearchIcon, MessageCircle, Eye, Users, Heart, Camera,
  Truck, CornerDownLeft, ArrowUp, ArrowDown,
} from 'lucide-vue-next'
import { ALL_FEATURES, getLocalizedFeatures } from '@/constants/features'

const props = defineProps({
  open: Boolean,
})

const emit = defineEmits(['close'])

const router = useRouter()
const { t } = useI18n()
const query = ref('')
const selectedIndex = ref(0)
const inputRef = ref(null)

const iconMap = {
  grade: Star, schedule: Calendar, card: CreditCard, cet: FileText,
  kaoyan: GraduationCap, collection: BookOpen, spare: DoorOpen,
  pe: Dumbbell, evaluate: PenLine, data: Database,
  ershou: ShoppingCart, lostandfound: SearchIcon, express: Heart,
  secret: Eye, dating: Users, topic: MessageCircle,
  photograph: Camera, delivery: Truck,
}

const academicIds = ['grade', 'schedule', 'card', 'cet', 'kaoyan', 'collection', 'spare', 'pe', 'evaluate', 'data']
const localizedFeatures = computed(() => getLocalizedFeatures(ALL_FEATURES, t))

const filtered = computed(() => {
  const q = query.value.trim().toLowerCase()
  if (!q) return localizedFeatures.value
  return localizedFeatures.value.filter((f) => {
    return f.name.toLowerCase().includes(q) || f.description.toLowerCase().includes(q)
  })
})

const academicItems = computed(() => filtered.value.filter(f => academicIds.includes(f.id)))
const communityItems = computed(() => filtered.value.filter(f => !academicIds.includes(f.id)))

const flatList = computed(() => [...academicItems.value, ...communityItems.value])

watch(() => props.open, (val) => {
  if (val) {
    query.value = ''
    selectedIndex.value = 0
    nextTick(() => inputRef.value?.focus())
  }
}, { immediate: true })

watch(query, () => {
  selectedIndex.value = 0
})

function navigate(item) {
  router.push(item.path)
  emit('close')
}

function onKeydown(e) {
  if (!flatList.value.length) return
  if (e.key === 'ArrowDown') {
    e.preventDefault()
    selectedIndex.value = (selectedIndex.value + 1) % flatList.value.length
  } else if (e.key === 'ArrowUp') {
    e.preventDefault()
    selectedIndex.value = (selectedIndex.value - 1 + flatList.value.length) % flatList.value.length
  } else if (e.key === 'Enter') {
    e.preventDefault()
    const item = flatList.value[selectedIndex.value]
    if (item) navigate(item)
  }
}

function handleGlobalShortcut(e) {
  if ((e.metaKey || e.ctrlKey) && e.key === 'k') {
    e.preventDefault()
    window.dispatchEvent(new CustomEvent('open-command-palette'))
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleGlobalShortcut)
})

onUnmounted(() => {
  window.removeEventListener('keydown', handleGlobalShortcut)
})

function getFlatIndex(item) {
  return flatList.value.indexOf(item)
}
</script>

<template>
  <DialogRoot :open="open">
    <DialogPortal>
      <Transition name="cp-overlay">
        <DialogOverlay
          v-if="open"
          class="fixed inset-0 bg-[var(--c-scrim)] z-[500] flex items-start justify-center pt-[18vh]"
          @click.self="emit('close')"
        >
          <Transition name="cp-content" appear>
            <DialogContent
              class="w-[540px] max-w-[92vw] bg-[var(--c-surface)] border border-[var(--c-border)] rounded-[var(--radius-card)] shadow-[var(--shadow-lg)] overflow-hidden"
              @keydown="onKeydown"
              @escape-key-down="emit('close')"
            >
              <!-- Search input -->
              <div class="flex items-center gap-3 px-4 py-3.5 border-b border-[var(--c-divider)]">
                <Search class="w-4 h-4 text-[var(--c-text-3)] shrink-0" />
                <input
                  ref="inputRef"
                  v-model="query"
                  :placeholder="t('commandPalette.searchPlaceholder')"
                  class="flex-1 bg-transparent outline-none text-sm font-medium text-[var(--c-text-1)] placeholder:text-[var(--c-text-3)]"
                />
                <button
                  type="button"
                  class="font-mono text-[10px] bg-[var(--c-bg)] border border-[var(--c-border)] rounded px-1.5 py-0.5 text-[var(--c-text-3)] cursor-pointer select-none"
                  @click="emit('close')"
                >ESC</button>
              </div>

              <!-- Results -->
              <div class="max-h-[340px] overflow-y-auto overscroll-contain py-1">
                <!-- Academic group -->
                <template v-if="academicItems.length">
                  <div class="editorial-eyebrow px-4 pt-2.5 pb-1">
                    {{ t('commandPalette.academicGroup') }}
                  </div>
                  <div
                    v-for="item in academicItems"
                    :key="item.id"
                    class="flex items-center gap-3 mx-2 rounded-[var(--radius-control)] px-3 py-2.5 cursor-pointer transition-colors"
                    :class="{ 'bg-[var(--c-primary-soft)] text-[var(--c-primary)]': getFlatIndex(item) === selectedIndex }"
                    @click="navigate(item)"
                    @mouseenter="selectedIndex = getFlatIndex(item)"
                  >
                    <component
                      :is="iconMap[item.id]"
                      v-if="iconMap[item.id]"
                      class="w-5 text-center shrink-0"
                      :class="getFlatIndex(item) === selectedIndex ? 'text-[var(--c-primary)]' : 'text-[var(--c-text-3)]'"
                      :size="16"
                    />
                    <span class="text-sm font-medium">{{ item.name }}</span>
                    <span class="ml-auto font-mono text-[11px] tabular-num text-[var(--c-text-3)]">{{ item.path }}</span>
                  </div>
                </template>

                <!-- Community group -->
                <template v-if="communityItems.length">
                  <div class="editorial-eyebrow px-4 pt-3 pb-1 border-t border-[var(--c-divider)] mt-1">
                    {{ t('commandPalette.communityGroup') }}
                  </div>
                  <div
                    v-for="item in communityItems"
                    :key="item.id"
                    class="flex items-center gap-3 mx-2 rounded-[var(--radius-control)] px-3 py-2.5 cursor-pointer transition-colors"
                    :class="{ 'bg-[var(--c-primary-soft)] text-[var(--c-primary)]': getFlatIndex(item) === selectedIndex }"
                    @click="navigate(item)"
                    @mouseenter="selectedIndex = getFlatIndex(item)"
                  >
                    <component
                      :is="iconMap[item.id]"
                      v-if="iconMap[item.id]"
                      class="w-5 text-center shrink-0"
                      :class="getFlatIndex(item) === selectedIndex ? 'text-[var(--c-primary)]' : 'text-[var(--c-text-3)]'"
                      :size="16"
                    />
                    <span class="text-sm font-medium">{{ item.name }}</span>
                    <span class="ml-auto font-mono text-[11px] tabular-num text-[var(--c-text-3)]">{{ item.path }}</span>
                  </div>
                </template>

                <!-- Empty state -->
                <div v-if="!flatList.length" class="px-4 py-8 text-center text-sm text-[var(--c-text-3)]">
                  {{ t('commandPalette.empty') }}
                </div>
              </div>

              <!-- Footer -->
              <div class="px-4 py-3 border-t border-[var(--c-divider)] bg-[var(--c-bg)] flex gap-4 text-[10px] text-[var(--c-text-3)]">
                <span class="flex items-center gap-1">
                  <kbd class="bg-[var(--c-bg)] border border-[var(--c-border)] rounded px-1 py-0.5"><ArrowUp :size="10" /></kbd>
                  <kbd class="bg-[var(--c-bg)] border border-[var(--c-border)] rounded px-1 py-0.5"><ArrowDown :size="10" /></kbd>
                  {{ t('commandPalette.navigate') }}
                </span>
                <span class="flex items-center gap-1">
                  <kbd class="bg-[var(--c-bg)] border border-[var(--c-border)] rounded px-1 py-0.5"><CornerDownLeft :size="10" /></kbd>
                  {{ t('commandPalette.open') }}
                </span>
                <span class="flex items-center gap-1">
                  <kbd class="bg-[var(--c-bg)] border border-[var(--c-border)] rounded px-1 py-0.5 text-[10px]">ESC</kbd>
                  {{ t('commandPalette.close') }}
                </span>
              </div>
            </DialogContent>
          </Transition>
        </DialogOverlay>
      </Transition>
    </DialogPortal>
  </DialogRoot>
</template>

<style scoped>
.cp-overlay-enter-active,
.cp-overlay-leave-active {
  transition: opacity 0.2s ease;
}
.cp-overlay-enter-from,
.cp-overlay-leave-to {
  opacity: 0;
}

.cp-content-enter-active {
  transition: all 0.2s ease-out;
}
.cp-content-leave-active {
  transition: all 0.15s ease-in;
}
.cp-content-enter-from {
  opacity: 0;
  transform: scale(0.96);
}
.cp-content-leave-to {
  opacity: 0;
  transform: scale(0.96);
}
</style>
