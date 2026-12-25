<script setup>
import { ChevronDown } from 'lucide-vue-next'
import PageBar from '@/components/ui/PageBar.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import AppLoading from '@/components/ui/AppLoading.vue'
import AppLoadFailed from '@/components/ui/AppLoadFailed.vue'
import { isTemporaryFailure } from '@/utils/loadError'
import AppButton from '@/components/ui/AppButton.vue'
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { querySpareRoom } from '@/api/spare'
import { useToast } from '@/composables/useToast'
import {
  createCampusOptions,
  createPeriodOptions,
  createRoomTypeOptions,
  createSingleDoubleOptions,
  createWeekDayOptions
} from './spareContent'

const router = useRouter()
const { error: showError } = useToast()
const { t } = useI18n()
const loading = ref(false)
const loadFailed = ref(false)
const showResult = ref(false)
const spareList = ref([])

/** 节次选项 value -> [startTime, endTime] 对应后端 1-20 */
const PERIOD_MAP = [
  [1, 2], [3, 3], [4, 5], [6, 7], [8, 9], [10, 12],
  [1, 4], [6, 9], [10, 12], [1, 9], [1, 12]
]

const campusOptions = computed(() => createCampusOptions(t))
const roomTypeOptions = computed(() => createRoomTypeOptions(t))
const weekDayOptions = computed(() => createWeekDayOptions(t))
const singleDoubleOptions = computed(() => createSingleDoubleOptions(t))
const periodOptions = computed(() => createPeriodOptions(t))

const zone = ref(0)
const type = ref(0)
const seatsMin = ref('')
const seatsMax = ref('')
/** 星期几：-1 不限(后端收 minWeek=0,maxWeek=6)，0 周一 … 6 周日 */
const dayOfWeek = ref(-1)
const weekType = ref(0)

onMounted(() => {
  dayOfWeek.value = -1
})
const classNumber = ref(0)

function buildQuery() {
  const [startTime, endTime] = PERIOD_MAP[classNumber.value] ?? [1, 2]
  const dw = dayOfWeek.value
  const minWeek = dw === -1 ? 0 : dw
  const maxWeek = dw === -1 ? 6 : dw
  const data = {
    zone: Number(zone.value),
    type: Number(type.value),
    startTime,
    endTime,
    minWeek,
    maxWeek,
    weekType: Number(weekType.value),
    classNumber: Number(classNumber.value)
  }
  const min = seatsMin.value !== '' && seatsMin.value != null ? parseInt(seatsMin.value, 10) : null
  const max = seatsMax.value !== '' && seatsMax.value != null ? parseInt(seatsMax.value, 10) : null
  if (min != null && !isNaN(min)) data.minSeating = min
  if (max != null && !isNaN(max)) data.maxSeating = max
  return data
}

function doSearch() {
  loading.value = true
  loadFailed.value = false
  showResult.value = true
  const data = buildQuery()
  querySpareRoom(data)
    .then((res) => {
      const list = res?.data?.data ?? res?.data ?? []
      spareList.value = Array.isArray(list) ? list : []
    })
    .catch((e) => {
      spareList.value = []
      if (isTemporaryFailure(e)) loadFailed.value = true
    })
    .finally(() => {
      loading.value = false
    })
}

function backToSearch() {
  showResult.value = false
}

const isEmpty = computed(() => !loading.value && spareList.value.length === 0)
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <!-- Search view -->
    <template v-if="!showResult">
      <!-- Sticky header -->
      <PageBar :title="t('spare.pageTitle')" landmark="rams" @back="$router.back()" />

      <div class="subpage-body max-w-lg mx-auto px-4 py-6">
        <!-- Form card -->
        <div class="ui-panel bg-[var(--c-surface)] rounded-2xl border border-[var(--c-border)] divide-y divide-[var(--c-border)]">
          <!-- Campus -->
          <div class="flex items-center px-4 h-[52px]">
            <label class="w-24 shrink-0 text-sm text-[var(--c-text)]">{{ t('spare.field.campus') }}</label>
            <select v-model.number="zone" class="h-full min-w-0 flex-1 text-right text-sm bg-transparent text-[var(--c-text)] outline-none appearance-none pr-1">
              <option v-for="opt in campusOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
            </select>
            <ChevronDown :size="16" class="ml-1.5 shrink-0 text-[var(--c-text-3)]" aria-hidden="true" />
          </div>
          <!-- Room type -->
          <div class="flex items-center px-4 h-[52px]">
            <label class="w-24 shrink-0 text-sm text-[var(--c-text)]">{{ t('spare.field.roomType') }}</label>
            <select v-model.number="type" class="h-full min-w-0 flex-1 text-right text-sm bg-transparent text-[var(--c-text)] outline-none appearance-none pr-1">
              <option v-for="opt in roomTypeOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
            </select>
            <ChevronDown :size="16" class="ml-1.5 shrink-0 text-[var(--c-text-3)]" aria-hidden="true" />
          </div>
          <!-- Seats min -->
          <div class="flex items-center px-4 h-[52px]">
            <label class="w-24 shrink-0 text-sm text-[var(--c-text)]">{{ t('spare.field.seatsMin') }}</label>
            <input
              type="text"
              inputmode="numeric"
              :placeholder="t('spare.optional')"
              v-model="seatsMin"
              @input="seatsMin = ($event.target.value || '').replace(/\D/g, '')"
              class="h-full min-w-0 flex-1 text-right text-sm bg-transparent text-[var(--c-text)] placeholder:text-[var(--c-text-tertiary)] outline-none"
            />
          </div>
          <!-- Seats max -->
          <div class="flex items-center px-4 h-[52px]">
            <label class="w-24 shrink-0 text-sm text-[var(--c-text)]">{{ t('spare.field.seatsMax') }}</label>
            <input
              type="text"
              inputmode="numeric"
              :placeholder="t('spare.optional')"
              v-model="seatsMax"
              @input="seatsMax = ($event.target.value || '').replace(/\D/g, '')"
              class="h-full min-w-0 flex-1 text-right text-sm bg-transparent text-[var(--c-text)] placeholder:text-[var(--c-text-tertiary)] outline-none"
            />
          </div>
          <!-- Day of week -->
          <div class="flex items-center px-4 h-[52px]">
            <label class="w-24 shrink-0 text-sm text-[var(--c-text)]">{{ t('spare.field.weekday') }}</label>
            <select v-model.number="dayOfWeek" class="h-full min-w-0 flex-1 text-right text-sm bg-transparent text-[var(--c-text)] outline-none appearance-none pr-1">
              <option v-for="opt in weekDayOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
            </select>
            <ChevronDown :size="16" class="ml-1.5 shrink-0 text-[var(--c-text-3)]" aria-hidden="true" />
          </div>
          <!-- Week type -->
          <div class="flex items-center px-4 h-[52px]">
            <label class="w-24 shrink-0 text-sm text-[var(--c-text)]">{{ t('spare.field.weekType') }}</label>
            <select v-model.number="weekType" class="h-full min-w-0 flex-1 text-right text-sm bg-transparent text-[var(--c-text)] outline-none appearance-none pr-1">
              <option v-for="opt in singleDoubleOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
            </select>
            <ChevronDown :size="16" class="ml-1.5 shrink-0 text-[var(--c-text-3)]" aria-hidden="true" />
          </div>
          <!-- Period -->
          <div class="flex items-center px-4 h-[52px]">
            <label class="w-24 shrink-0 text-sm text-[var(--c-text)]">{{ t('spare.field.period') }}</label>
            <select v-model.number="classNumber" class="h-full min-w-0 flex-1 text-right text-sm bg-transparent text-[var(--c-text)] outline-none appearance-none pr-1">
              <option v-for="opt in periodOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
            </select>
            <ChevronDown :size="16" class="ml-1.5 shrink-0 text-[var(--c-text-3)]" aria-hidden="true" />
          </div>
        </div>

        <!-- Search button -->
        <AppButton
          type="button"
          class="ui-btn-primary mt-6 w-full py-3 active:opacity-80 transition-opacity"
          @click="doSearch"
        >
          {{ t('spare.search') }}
        </AppButton>
      </div>
    </template>

    <!-- Result view -->
    <template v-else>
      <!-- Sticky header -->
      <PageBar :title="t('spare.resultTitle')" landmark="rams" @back="backToSearch" />

      <div class="subpage-body max-w-lg mx-auto px-4 py-6">
        <!-- Loading -->
        <AppLoading v-if="loading" :label="t('common.loading')" class="py-16" />

        <AppLoadFailed v-else-if="loadFailed" @retry="doSearch" />
        <!-- Results ledger -->
        <template v-else>
          <p class="editorial-eyebrow mb-3">{{ t('spare.resultList') }}</p>
          <div v-if="spareList.length > 0" class="ui-panel bg-[var(--c-surface)] border border-[var(--c-border)] divide-y divide-[var(--c-divider)]">
            <div
              v-for="(item, index) in spareList"
              :key="item.number || index"
              class="px-4 py-3.5"
            >
              <div class="flex items-baseline justify-between gap-3 mb-1.5">
                <h4 class="text-base font-semibold text-[var(--c-text-1)]">{{ item.name || item.number || '—' }}</h4>
                <span class="font-mono tabular-num text-xs text-[var(--c-primary)]">{{ item.number || '—' }}</span>
              </div>
              <div class="grid grid-cols-1 sm:grid-cols-3 gap-1 text-xs text-[var(--c-text-2)]">
                <p>{{ t('spare.result.type') }}：{{ item.type || '—' }}</p>
                <p>{{ t('spare.result.campus') }}：{{ item.zone || '—' }}</p>
                <p class="tabular-num">{{ t('spare.result.seats') }}：{{ item.classSeating || '—' }}</p>
              </div>
            </div>
          </div>

          <AppEmpty v-if="isEmpty" category="no-results" :title="t('spare.empty')" />
        </template>
      </div>
    </template>
  </div>
</template>
