import { computed, ref } from 'vue'
import { getSchools, SCHOOL_NOT_AVAILABLE } from '@/api/school.js'

/** 仅保存上次成功登录的非默认学校 id */
export const REMEMBERED_SCHOOL_KEY = 'gdei_login_school'

function readRemembered(storage) {
  try {
    return storage?.getItem?.(REMEMBERED_SCHOOL_KEY) || ''
  } catch (_) {
    return ''
  }
}

function writeRemembered(storage, id) {
  try {
    if (id) storage?.setItem?.(REMEMBERED_SCHOOL_KEY, id)
    else storage?.removeItem?.(REMEMBERED_SCHOOL_KEY)
  } catch (_) {
    // Ignore storage failures: the picker falls back to the default school.
  }
}

// The demo school is reached through the page's own demo entry, never through the picker.
const HIDDEN_SCHOOL_IDS = new Set(['demo'])

/**
 * Keep only well-formed, unique, pickable entries from GET /api/schools.
 * @param {unknown} raw
 * @returns {Array<{ id: string, name: string, capabilities: string[], isDefault: boolean, experimental: boolean }>}
 */
export function normalizeSchools(raw) {
  if (!Array.isArray(raw)) return []
  const seen = new Set()
  const schools = []
  for (const item of raw) {
    const id = typeof item?.id === 'string' ? item.id : ''
    if (!id || seen.has(id) || HIDDEN_SCHOOL_IDS.has(id)) continue
    seen.add(id)
    const name = typeof item.name === 'string' && item.name.trim() ? item.name.trim() : id
    const capabilities = Array.isArray(item.capabilities)
      ? item.capabilities.filter((value) => typeof value === 'string')
      : []
    schools.push({ id, name, capabilities, isDefault: item.isDefault === true, experimental: item.experimental === true })
  }
  return schools
}

/**
 * School choice for the login page. The list is optional: while it loads, on
 * failure, or with a single school, the page logs in without `schoolId`.
 */
export function useSchoolPicker({ fetchSchools = getSchools, storage = globalThis?.localStorage } = {}) {
  const schools = ref([])
  const selectedId = ref('')
  // { id, name } of the school the backend just rejected with SCHOOL_NOT_AVAILABLE
  const unavailableSchool = ref(null)

  const showPicker = computed(() => schools.value.length > 1)
  const selectedSchool = computed(() => schools.value.find((school) => school.id === selectedId.value) || null)
  const isExperimental = computed(() => selectedSchool.value?.experimental === true)
  const signInOnly = computed(() => selectedSchool.value?.capabilities.length === 0)
  const unavailable = computed(() => Boolean(unavailableSchool.value))
  /** True while the rejected school is still the selected one. */
  const selectionInvalid = computed(() => unavailable.value && unavailableSchool.value.id === selectedId.value)

  function defaultSchoolId(list) {
    return (list.find((school) => school.isDefault) || list[0])?.id || ''
  }

  function applyList(list, { keepSelection = false } = {}) {
    schools.value = list
    if (!list.length) {
      selectedId.value = ''
      return
    }
    const offered = (id) => list.some((school) => school.id === id && !school.isDefault)
    const remembered = readRemembered(storage)
    if (remembered && !offered(remembered)) writeRemembered(storage, '')
    if (keepSelection && list.some((school) => school.id === selectedId.value)) return
    selectedId.value = remembered && offered(remembered) ? remembered : defaultSchoolId(list)
  }

  async function loadSchools(options) {
    let list = []
    try {
      const res = await fetchSchools()
      list = normalizeSchools(res?.data)
    } catch (_) {
      list = []
    }
    // A failed or empty response leaves the page exactly as it was before schools existed.
    // A failed refresh keeps the list the user is already looking at.
    if (!list.length) {
      if (options?.keepSelection && schools.value.length) return
      schools.value = []
      selectedId.value = ''
      return
    }
    applyList(list, options)
  }

  function selectSchool(id) {
    selectedId.value = id
    unavailableSchool.value = null
  }

  /** `schoolId` for the login body, or undefined for the default school. */
  function loginSchoolId() {
    return showPicker.value && !selectedSchool.value?.isDefault ? selectedSchool.value?.id : undefined
  }

  /** Call after a successful login with the id that was sent (or undefined). */
  function rememberSchool(id) {
    writeRemembered(storage, id || '')
  }

  function isSchoolUnavailableError(error) {
    return error?.errorCode === SCHOOL_NOT_AVAILABLE
  }

  /** Mark the error and refresh the list once; the failed school is forgotten. */
  async function handleSchoolUnavailable(failedId) {
    const failed = failedId
      ? schools.value.find((school) => school.id === failedId)
      : schools.value.find((school) => school.isDefault)
    unavailableSchool.value = { id: failed?.id || failedId || '', name: failed?.name || '' }
    if (failedId && readRemembered(storage) === failedId) writeRemembered(storage, '')
    await loadSchools({ keepSelection: true })
  }

  return {
    schools,
    selectedId,
    selectedSchool,
    showPicker,
    isExperimental,
    signInOnly,
    unavailable,
    unavailableSchool,
    selectionInvalid,
    loadSchools,
    selectSchool,
    loginSchoolId,
    rememberSchool,
    isSchoolUnavailableError,
    handleSchoolUnavailable
  }
}
