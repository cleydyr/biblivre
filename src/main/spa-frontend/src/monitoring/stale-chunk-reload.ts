/**
 * Reloads the page once when a lazily loaded chunk can't be fetched.
 *
 * After a deploy, a tab still running the previous build asks for hashed
 * chunks that no longer exist, and the import fails with "Failed to fetch
 * dynamically imported module". Reloading picks up the new build. Vite fires
 * `vite:preloadError` for every failed dynamic import; cancelling it stops the
 * error from being thrown (and reported).
 *
 * If the page was already reloaded for this reason a moment ago, the chunk is
 * genuinely missing: the error is left to propagate so it gets reported, and
 * the user doesn't end up in a reload loop.
 */

export const RELOAD_KEY = 'biblivre:stale-chunk-reload-at'

/** A second failure within this window after a reload is not retried. */
export const RELOAD_GUARD_MS = 10_000

export interface StaleChunkReloadDeps {
  target: Pick<Window, 'addEventListener'>
  storage: Pick<Storage, 'getItem' | 'setItem'>
  reload: () => void
  now?: () => number
}

export function handleStaleChunk(
  event: Event,
  { storage, reload, now = Date.now }: Omit<StaleChunkReloadDeps, 'target'>,
) {
  const lastReload = Number(storage.getItem(RELOAD_KEY))

  if (lastReload && now() - lastReload < RELOAD_GUARD_MS) {
    return
  }

  storage.setItem(RELOAD_KEY, String(now()))
  event.preventDefault()
  reload()
}

export function installStaleChunkReload(deps: StaleChunkReloadDeps) {
  deps.target.addEventListener('vite:preloadError', (event) =>
    handleStaleChunk(event, deps),
  )
}
