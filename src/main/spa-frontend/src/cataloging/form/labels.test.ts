import { describe, expect, it } from 'vitest'

import { datafieldLabel, indicatorValueLabel, subfieldLabel } from './labels'

describe('form labels', () => {
  it('reads holding labels from the holding translations', () => {
    // The bibliographic and holding keys word 949 differently.
    expect(datafieldLabel('949')).toBe('Tombo patrimonial')
    expect(datafieldLabel('949', 'holding')).toBe('Tombo Patrimonial')
    expect(subfieldLabel('949', 'a', 'holding')).toBe('Tombo Patrimonial')
    expect(indicatorValueLabel('852', 1, '1', 'holding')).toBe('CDD')
  })

  it('falls back to the tag when a holding field has no translation', () => {
    expect(datafieldLabel('999', 'holding')).toBe('999')
  })
})
