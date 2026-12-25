import { describe, expect, it, vi } from 'vitest'
import { loadDisplayFont } from './displayFont'

describe('loadDisplayFont', () => {
  it('loads only the face set of the requested locale', async () => {
    const loaders = { 'zh-CN': vi.fn().mockResolvedValue(), 'zh-HK': vi.fn().mockResolvedValue() }
    await expect(loadDisplayFont('zh-HK', loaders)).resolves.toBe(true)
    expect(loaders['zh-HK']).toHaveBeenCalledTimes(1)
    expect(loaders['zh-CN']).not.toHaveBeenCalled()
  })

  it('leaves locales without a web face on the system serif', async () => {
    await expect(loadDisplayFont('ja', {})).resolves.toBe(false)
  })

  it('does not reject when the font cannot be downloaded', async () => {
    const loaders = { 'zh-CN': vi.fn().mockRejectedValue(new Error('offline')) }
    await expect(loadDisplayFont('zh-CN', loaders)).resolves.toBe(false)
  })
})
