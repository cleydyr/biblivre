import { describe, expect, it } from 'vitest'

import { parseFeatureOverrides } from './features'

describe('parseFeatureOverrides', () => {
  it('returns an empty set when the variable is missing', () => {
    expect(parseFeatureOverrides(undefined).size).toBe(0)
  })

  it('splits comma-separated names and ignores blanks', () => {
    expect([
      ...parseFeatureOverrides(
        ' cataloging_bibliographic, ,search_intelligent ',
      ),
    ]).toEqual(['cataloging_bibliographic', 'search_intelligent'])
  })
})
