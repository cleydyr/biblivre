/**
 * Pure helpers for the legacy-page monitoring (legacy-entry.ts), kept apart so
 * they can be tested without initialising Sentry.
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

/** Matches "X is not defined" (Chrome, Firefox) and "Can't find variable: X" (Safari). */
const MISSING_GLOBAL = /\bis not defined\b|\bCan't find variable\b/

export function isMissingGlobalError(message: string): boolean {
  return MISSING_GLOBAL.test(message)
}

/**
 * The per-library translations file is named `<schema>.<lang>.<random>.i18n.js`
 * and the random part changes on every restart; replace it so failures of the
 * same file group together.
 */
export function normalizeResourcePath(path: string): string {
  return path.replace(/\.[^./]+\.i18n\.js$/, '.*.i18n.js')
}

/** Last path segment, used to group load failures of the same file. */
export function resourceFileName(path: string): string {
  const end = path.search(/[?#]/)
  const withoutQuery = end === -1 ? path : path.slice(0, end)

  return withoutQuery.slice(withoutQuery.lastIndexOf('/') + 1)
}
