/**
 * Tracks whether the page is being left, so AJAX failures caused by leaving
 * it can be ignored.
 */

/**
 * How long after `beforeunload` a status-0 AJAX failure still counts as
 * caused by leaving the page. `beforeunload` can be cancelled, or followed by
 * a download that never unloads the page (reports use `window.open(_top)`), so
 * it can't flip a permanent flag.
 */
export const UNLOAD_GRACE_MS = 3000

export interface PageLifecycle {
  onPageHide: () => void
  onPageShow: () => void
  onBeforeUnload: () => void
  isLeavingPage: () => boolean
}

export function createPageLifecycle(
  now: () => number = Date.now,
): PageLifecycle {
  let pageHidden = false
  let beforeUnloadAt: number | undefined

  return {
    onPageHide: () => {
      pageHidden = true
    },
    // Restored from the back/forward cache: the page is live again.
    onPageShow: () => {
      pageHidden = false
      beforeUnloadAt = undefined
    },
    onBeforeUnload: () => {
      beforeUnloadAt = now()
    },
    isLeavingPage: () =>
      pageHidden ||
      (beforeUnloadAt !== undefined &&
        now() - beforeUnloadAt < UNLOAD_GRACE_MS),
  }
}
