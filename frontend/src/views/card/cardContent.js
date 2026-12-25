export function formatCardAmount(amount, t) {
  const parsed = parseFloat(amount)
  if (Number.isNaN(parsed)) {
    return String(amount)
  }

  const prefix = parsed >= 0 ? '+' : ''
  return `${prefix}${parsed}${t('card.amountUnit')}`
}
