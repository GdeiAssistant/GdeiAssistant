import { readonly, ref } from 'vue'

const translated = ref(false)
const showsOriginal = ref(false)
const reloadKey = ref(0)
const selections = new Map()
const keptSelections = new Map()
let view = 0

/**
 * Puts the language and the current view on a request; the original is what Simplified Chinese gets.
 * A query that is sent as POST sets `readsContent`; other writes keep messages in the user's language.
 */
export function applyTranslationView(config, locale) {
  config.translationView = view
  const readsContent = config.readsContent || (config.method || 'get').toLowerCase() === 'get'
  const readsOriginal = showsOriginal.value && readsContent
  config.headers['Accept-Language'] = readsOriginal ? 'zh-CN' : locale
}

/** A late answer to a request of an earlier view says nothing about what is on screen now. */
export function noteTranslatedResponse(response) {
  if (response.headers?.['x-machine-translated'] === 'true' && response.config?.translationView === view) {
    translated.value = true
  }
}

/** Starts a new view: another page or another language. */
export function resetTranslationView() {
  view += 1
  translated.value = false
  showsOriginal.value = false
  keptSelections.clear()
}

/** A ref for a tab, term or keyword that stays selected when the switch loads the page again. */
export function useKeptSelection(name, initial) {
  const selection = ref(keptSelections.has(name) ? keptSelections.get(name) : initial)
  keptSelections.delete(name)
  selections.set(name, selection)
  return selection
}

function toggleOriginal() {
  view += 1
  selections.forEach((selection, name) => keptSelections.set(name, selection.value))
  showsOriginal.value = !showsOriginal.value
  reloadKey.value += 1
}

export function useMachineTranslation() {
  return {
    translated: readonly(translated),
    showsOriginal: readonly(showsOriginal),
    reloadKey: readonly(reloadKey),
    toggleOriginal
  }
}
