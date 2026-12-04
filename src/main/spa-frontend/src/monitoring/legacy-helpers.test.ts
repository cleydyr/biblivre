import { describe, expect, it } from 'vitest'

import {
  createPageLifecycle,
  isMissingGlobalError,
  normalizeResourcePath,
  resourceFileName,
  UNLOAD_GRACE_MS,
} from './legacy-helpers'

describe('createPageLifecycle', () => {
  it('treats a hidden page as leaving until it is shown again', () => {
    const page = createPageLifecycle(() => 0)

    expect(page.isLeavingPage()).toBe(false)

    page.onPageHide()
    expect(page.isLeavingPage()).toBe(true)

    page.onPageShow()
    expect(page.isLeavingPage()).toBe(false)
  })

  it('only counts beforeunload for a short while', () => {
    let now = 1000
    const page = createPageLifecycle(() => now)

    page.onBeforeUnload()
    expect(page.isLeavingPage()).toBe(true)

    // A cancelled prompt or a download never unloads the page.
    now += UNLOAD_GRACE_MS
    expect(page.isLeavingPage()).toBe(false)
  })
})

describe('isMissingGlobalError', () => {
  it.each(['jQuery is not defined', "Can't find variable: Translations"])(
    'matches %s',
    (message) => {
      expect(isMissingGlobalError(message)).toBe(true)
    },
  )

  it('ignores other errors', () => {
    expect(
      isMissingGlobalError(
        "Cannot read properties of undefined (reading 'id')",
      ),
    ).toBe(false)
  })
})

describe('normalizeResourcePath', () => {
  it('replaces the random part of the translations file name', () => {
    expect(
      normalizeResourcePath('/bib/static/scripts/bib.pt-BR.8461723.i18n.js'),
    ).toBe('/bib/static/scripts/bib.pt-BR.*.i18n.js')
  })

  it('leaves other scripts alone', () => {
    expect(normalizeResourcePath('/static/scripts/jquery.js')).toBe(
      '/static/scripts/jquery.js',
    )
  })
})

describe('resourceFileName', () => {
  it('keeps the last path segment without the query string', () => {
    expect(resourceFileName('https://x/static/scripts/jquery.js?v=1')).toBe(
      'jquery.js',
    )
  })
})
