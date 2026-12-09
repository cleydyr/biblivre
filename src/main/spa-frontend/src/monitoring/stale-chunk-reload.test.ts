import { describe, expect, it, vi } from 'vitest'

import {
  handleStaleChunk,
  installStaleChunkReload,
  RELOAD_GUARD_MS,
  RELOAD_KEY,
} from './stale-chunk-reload'

function memoryStorage() {
  const values = new Map<string, string>()

  return {
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => void values.set(key, value),
  }
}

function preloadError() {
  return new Event('vite:preloadError', { cancelable: true })
}

describe('handleStaleChunk', () => {
  it('reloads once and stops the error from being thrown', () => {
    const storage = memoryStorage()
    const reload = vi.fn()
    const event = preloadError()

    handleStaleChunk(event, { storage, reload, now: () => 5000 })

    expect(reload).toHaveBeenCalledTimes(1)
    expect(event.defaultPrevented).toBe(true)
    expect(storage.getItem(RELOAD_KEY)).toBe('5000')
  })

  it('lets the error through when it fails again right after a reload', () => {
    const storage = memoryStorage()
    storage.setItem(RELOAD_KEY, '5000')
    const reload = vi.fn()
    const event = preloadError()

    handleStaleChunk(event, {
      storage,
      reload,
      now: () => 5000 + RELOAD_GUARD_MS - 1,
    })

    expect(reload).not.toHaveBeenCalled()
    expect(event.defaultPrevented).toBe(false)
  })

  it('reloads again for a later deploy', () => {
    const storage = memoryStorage()
    storage.setItem(RELOAD_KEY, '5000')
    const reload = vi.fn()

    handleStaleChunk(preloadError(), {
      storage,
      reload,
      now: () => 5000 + RELOAD_GUARD_MS,
    })

    expect(reload).toHaveBeenCalledTimes(1)
  })
})

describe('installStaleChunkReload', () => {
  it('handles vite:preloadError on the target', () => {
    const target = new EventTarget()
    const reload = vi.fn()
    installStaleChunkReload({
      target: target as unknown as Window,
      storage: memoryStorage(),
      reload,
    })

    const event = preloadError()
    target.dispatchEvent(event)

    expect(reload).toHaveBeenCalledTimes(1)
    expect(event.defaultPrevented).toBe(true)
  })
})
