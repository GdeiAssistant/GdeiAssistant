/** Goes back inside the site; a page opened directly has no history, so it falls back to its parent. */
export function goBackOr(router, fallback) {
  if (window.history.state?.back) router.back()
  else router.push(fallback)
}
