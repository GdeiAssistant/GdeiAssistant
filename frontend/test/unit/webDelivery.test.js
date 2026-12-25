import { readFileSync } from 'node:fs'
import { expect, it } from 'vitest'

it('keeps security headers on all responses, including errors and static files', () => {
  const config = readFileSync('nginx.conf', 'utf8').replace(/#.*$/gm, '')
  const firstLocation = config.search(/\blocation\s/)
  expect(firstLocation).toBeGreaterThan(0)
  expect(config.slice(firstLocation)).not.toMatch(/\badd_header\s/)

  const headers = new Map()
  for (const [, name, value] of config.matchAll(/add_header\s+([\w-]+)\s+"([^"]+)"\s+always;/g)) {
    headers.set(name, value)
  }
  expect(headers.get('X-Content-Type-Options')).toBe('nosniff')
  expect(headers.get('Referrer-Policy')).toBe('strict-origin-when-cross-origin')
  expect(headers.get('X-Frame-Options')).toBe('DENY')
  expect(headers.get('Permissions-Policy')?.split(/,\s*/)).toEqual(
    expect.arrayContaining(['camera=()', 'geolocation=()', 'microphone=(self)'])
  )
  expect(headers.get('Content-Security-Policy')?.split(/;\s*/)).toEqual(expect.arrayContaining([
    "default-src 'self'", "script-src 'self'", "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data: blob: https:", "media-src 'self' data: blob: https:",
    "connect-src 'self' https: wss:", "object-src 'none'", "base-uri 'self'",
    "form-action 'self'", "frame-ancestors 'none'"
  ]))
})

it('loads the theme synchronously in the head and keeps scripts external', () => {
  const doc = new DOMParser().parseFromString(readFileSync('index.html', 'utf8'), 'text/html')
  expect(doc.head.querySelector('script[src="/theme.js"]:not([defer],[async],[type])')).toBeTruthy()
  for (const script of doc.scripts) {
    expect(script.getAttribute('src')?.trim()).toBeTruthy()
    expect(script.textContent.trim()).toBe('')
  }
})

it('never inlines fonts, which the content security policy would block', async () => {
  const { default: config } = await import('../../vite.config.js')
  expect(config.build.assetsInlineLimit('noto-serif-sc-4-900-normal.woff2')).toBe(false)
  expect(config.build.assetsInlineLimit('noto-serif-sc-4-900-normal.woff')).toBe(false)
  expect(config.build.assetsInlineLimit('kapok-day.svg')).toBeUndefined()
})
