import { describe, expect, it } from 'vitest'

import {
  applyIsbnLookup,
  filledTagsToReplace,
  firstIsbnInForm,
  looksLikeIsbn,
  lookupToOccurrences,
  normalizeIsbn,
} from './isbnLookup'
import { fromMarcJson } from './model'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

const titleField = {
  material_type: ['book'],
  datafield: '245',
  collapsed: false,
  repeatable: false,
  subfields: [],
  sortOrder: 245,
  indicator1: ['0', '1'],
  indicator2: ['0', '1', '2'],
} as unknown as CataloguingFormField

describe('ISBN lookup', () => {
  it('normalizes and recognizes ISBN-10 and ISBN-13', () => {
    expect(normalizeIsbn('978-85-359-1484-9')).toBe('9788535914849')
    expect(normalizeIsbn(' 0-306-40615-x ')).toBe('030640615X')
    expect(looksLikeIsbn('9788535914849')).toBe(true)
    expect(looksLikeIsbn('030640615X')).toBe(true)
    expect(looksLikeIsbn('12345')).toBe(false)
    expect(looksLikeIsbn('97885359148X9')).toBe(false)
  })

  it('falls back to the first non-blank 020 $a in the form', () => {
    const values = fromMarcJson({
      '020': [{ a: [' '] }, { a: ['85-359-1484-X '] }],
    })

    expect(firstIsbnInForm(values)).toBe('85-359-1484-X')
    expect(firstIsbnInForm(fromMarcJson({}))).toBe('')
  })

  it('groups datafields by tag, with the form default for blank indicators', () => {
    const occurrences = lookupToOccurrences(
      [
        {
          tag: '245',
          ind1: ' ',
          ind2: '0',
          subfields: [
            { code: 'a', value: '1984' },
            { code: 'c', value: 'George Orwell' },
          ],
        },
        {
          tag: '650',
          ind1: ' ',
          ind2: '4',
          subfields: [{ code: 'a', value: 'Distopia' }],
        },
        {
          tag: '650',
          ind1: ' ',
          ind2: '4',
          subfields: [{ code: 'a', value: 'Ficção' }],
        },
      ],
      [titleField],
    )

    expect(occurrences).toEqual({
      '245': [
        {
          ind1: '0',
          ind2: '0',
          subfields: { a: ['1984'], c: ['George Orwell'] },
        },
      ],
      '650': [
        { ind2: '4', subfields: { a: ['Distopia'] } },
        { ind2: '4', subfields: { a: ['Ficção'] } },
      ],
    })
  })

  it('replaces only the looked-up tags and reports the filled ones', () => {
    const values = fromMarcJson({
      '020': [{ a: [''] }],
      '245': [{ ind1: '1', ind2: '0', a: ['Old title'] }],
      '500': [{ a: ['Kept note'] }],
    })
    const lookup = {
      '020': [{ subfields: { a: ['9788535914849'] } }],
      '245': [{ ind1: '1', ind2: '0', subfields: { a: ['1984'] } }],
    }

    expect(filledTagsToReplace(values, lookup)).toEqual(['245'])

    const applied = applyIsbnLookup(values, lookup)
    expect(applied.datafields['245']).toEqual(lookup['245'])
    expect(applied.datafields['020']).toEqual(lookup['020'])
    expect(applied.datafields['500']).toEqual(values.datafields['500'])
  })
})
