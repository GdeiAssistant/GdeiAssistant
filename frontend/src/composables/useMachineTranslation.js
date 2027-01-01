import { readonly, ref } from 'vue'

const translated = ref(false)
const showsOriginal = ref(false)
const reloadKey = ref(0)
let view = 0

/** Puts the language and the current view on a request; the original is what Simplified Chinese gets. */
export function applyTranslationView(config, locale) {
  config.translationView = view
  const readsOriginal = showsOriginal.value && (config.method || 'get').toLowerCase() === 'get'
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
}

function toggleOriginal() {
  view += 1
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
