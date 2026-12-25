import { describe, expect, it } from 'vitest'

import {
  getCatalogue,
  getDateLocale,
  isSupportedLanguage,
  resolveLanguage,
} from './locales'

describe('languages', () => {
  it('uses the translation of the base language for a regional variant', () => {
    expect(resolveLanguage('es-MX')).toBe('es-MX')
    expect(getCatalogue('es-MX')).toBe(getCatalogue('es'))
  })

  it('falls back to Portuguese when the app has no translation', () => {
    expect(isSupportedLanguage('fr-FR')).toBe(false)
    expect(resolveLanguage('fr-FR')).toBe('pt-BR')
    expect(resolveLanguage('')).toBe('pt-BR')
    expect(resolveLanguage(undefined)).toBe('pt-BR')
  })

  it('rejects language names that Intl cannot use', () => {
    expect(resolveLanguage('es_custom_library')).toBe('pt-BR')
  })

  it('writes the day first in every language', () => {
    const fifthOfApril = new Date(2026, 3, 5)

    for (const language of ['pt-BR', 'en-US', 'es']) {
      expect(
        Intl.DateTimeFormat(getDateLocale(language), {
          dateStyle: 'short',
        }).format(fifthOfApril),
      ).toMatch(/^0?5\/0?4\//)
    }
  })
})
