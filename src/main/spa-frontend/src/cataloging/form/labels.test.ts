import { describe, expect, it } from 'vitest'

import { createLegacyTranslator } from '../../legacy_translations/lib'

import { datafieldLabel, indicatorValueLabel, subfieldLabel } from './labels'

const translator = createLegacyTranslator()

describe('form labels', () => {
  it('reads holding labels from the holding translations', () => {
    // The bibliographic and holding keys word 949 differently.
    expect(datafieldLabel(translator, '949')).toBe('Tombo patrimonial')
    expect(datafieldLabel(translator, '949', 'holding')).toBe(
      'Tombo Patrimonial',
    )
    expect(subfieldLabel(translator, '949', 'a', 'holding')).toBe(
      'Tombo Patrimonial',
    )
    expect(indicatorValueLabel(translator, '852', 1, '1', 'holding')).toBe(
      'CDD',
    )
  })

  it('falls back to the tag when a holding field has no translation', () => {
    expect(datafieldLabel(translator, '999', 'holding')).toBe('999')
  })
})
