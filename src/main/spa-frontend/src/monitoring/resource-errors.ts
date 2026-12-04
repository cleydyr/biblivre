/**
 * Helpers for reporting scripts and stylesheets that fail to load on the
 * legacy pages (see legacy-entry.ts).
 */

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
