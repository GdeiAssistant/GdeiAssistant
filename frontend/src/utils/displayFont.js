// The Chinese display faces are large, so each locale only registers the set it needs. Browsers
// then fetch just the unicode-range slices for the characters on screen.
const loadSimplified = () => import('@fontsource/noto-serif-sc/900.css')
const loadTraditional = () => import('@fontsource/noto-serif-hk/900.css')

const DISPLAY_FONT_LOADERS = {
  'zh-CN': loadSimplified,
  en: loadSimplified,
  'zh-HK': loadTraditional,
  'zh-TW': loadTraditional
}

export function loadDisplayFont(locale, loaders = DISPLAY_FONT_LOADERS) {
  const load = loaders[locale]
  // ja and ko use the system serif; a failed download keeps the serif fallback.
  return load ? load().then(() => true, () => false) : Promise.resolve(false)
}
