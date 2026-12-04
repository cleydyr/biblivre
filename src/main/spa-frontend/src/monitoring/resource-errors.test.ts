import { describe, expect, it } from 'vitest'

import {
  isMissingGlobalError,
  normalizeResourcePath,
  resourceFileName,
} from './resource-errors'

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

  it('handles a bare file name', () => {
    expect(resourceFileName('jquery.js')).toBe('jquery.js')
  })
})
