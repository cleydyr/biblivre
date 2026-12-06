import { describe, expect, it } from 'vitest'

import { getFormSection, groupIntoSections } from './sections'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

const field = (datafield: string) =>
  ({ datafield, collapsed: false }) as unknown as CataloguingFormField

describe('cataloguing form sections', () => {
  it.each([
    ['100', 'title'],
    ['245', 'title'],
    ['246', 'title'],
    ['250', 'publication'],
    ['260', 'publication'],
    ['300', 'description'],
    ['490', 'description'],
    ['020', 'numbers'],
    ['090', 'numbers'],
    ['500', 'notes'],
    ['650', 'subjects'],
    ['700', 'other'],
    ['856', 'other'],
    ['947', 'other'],
  ])('puts %s in the %s section', (tag, section) => {
    expect(getFormSection(tag)).toBe(section)
  })

  it('orders sections the way an item is described and drops empty ones', () => {
    const sections = groupIntoSections(
      ['020', '245', '650', '100', '500'].map(field),
    )

    expect(sections.map((section) => section.id)).toEqual([
      'title',
      'numbers',
      'subjects',
      'notes',
    ])
    // Fields of the same rank keep the order they were given in.
    expect(sections[0].fields.map((f) => f.datafield)).toEqual(['245', '100'])
  })

  it('orders a section as filled, then core, then other fields', () => {
    const [title] = groupIntoSections(
      ['100', '110', '111', '245', '246'].map(field),
      new Set(['246', '110']),
    )

    expect(title.fields.map((f) => f.datafield)).toEqual([
      '110',
      '246',
      '100',
      '245',
      '111',
    ])
  })
})
