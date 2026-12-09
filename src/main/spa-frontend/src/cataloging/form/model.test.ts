import { describe, expect, it } from 'vitest'

import {
  fromMarcJson,
  getFormFieldsForMaterial,
  hasTitle,
  marcHasTitle,
  recordFormReducer,
  toMarcJson,
  withFilledFields,
  withFormFields,
} from './model'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

const field = (overrides: Partial<CataloguingFormField>) =>
  ({
    material_type: ['book'],
    datafield: '245',
    collapsed: false,
    repeatable: false,
    subfields: [],
    sortOrder: 245,
    ...overrides,
  }) as CataloguingFormField

const titleField = field({ datafield: '245', indicator1: ['0', '1'] })
const subjectField = field({ datafield: '650', repeatable: true })

describe('cataloguing form model', () => {
  it('round-trips a record json, keeping control fields and unknown tags', () => {
    const json = {
      '000': '00000nam a2200000 a 4500',
      '005': '20240101',
      '245': [{ ind1: '1', ind2: '0', a: ['Dom Casmurro'], c: ['Machado'] }],
      '999': [{ a: ['kept'] }],
    }

    expect(toMarcJson(fromMarcJson(json))).toEqual(json)
  })

  it('drops blank subfields and occurrences without values', () => {
    const values = withFormFields(fromMarcJson({}), [titleField, subjectField])

    const edited = recordFormReducer(values, {
      type: 'setSubfield',
      tag: '245',
      occurrence: 0,
      code: 'a',
      index: 0,
      value: 'Iracema',
    })

    expect(toMarcJson(edited)).toEqual({
      '245': [{ ind1: '0', a: ['Iracema'] }],
    })
  })

  it('defaults indicators of new occurrences to their first option', () => {
    const values = withFormFields(fromMarcJson({}), [titleField])

    expect(values.datafields['245']).toEqual([{ ind1: '0', subfields: {} }])
  })

  it('repeats and removes subfield values', () => {
    let values = fromMarcJson({ '650': [{ a: ['História'] }] })

    values = recordFormReducer(values, {
      type: 'addSubfield',
      tag: '650',
      occurrence: 0,
      code: 'a',
    })
    values = recordFormReducer(values, {
      type: 'setSubfield',
      tag: '650',
      occurrence: 0,
      code: 'a',
      index: 1,
      value: 'Brasil',
    })

    expect(values.datafields['650'][0].subfields.a).toEqual([
      'História',
      'Brasil',
    ])

    values = recordFormReducer(values, {
      type: 'removeSubfield',
      tag: '650',
      occurrence: 0,
      code: 'a',
      index: 0,
    })

    expect(values.datafields['650'][0].subfields.a).toEqual(['Brasil'])
  })

  it('keeps one empty occurrence when the last one is removed', () => {
    let values = fromMarcJson({
      '650': [{ a: ['História'] }, { a: ['Brasil'] }],
    })

    values = recordFormReducer(values, {
      type: 'addOccurrence',
      field: subjectField,
    })
    expect(values.datafields['650']).toHaveLength(3)

    for (let i = 0; i < 3; i++) {
      values = recordFormReducer(values, {
        type: 'removeOccurrence',
        field: subjectField,
        occurrence: 0,
      })
    }

    expect(values.datafields['650']).toEqual([{ subfields: {} }])
  })

  it('lists the fields of a material type in form order', () => {
    const fields = [
      field({ datafield: '650', sortOrder: 650 }),
      field({ datafield: '100', sortOrder: 100 }),
      field({ datafield: '022', sortOrder: 22, material_type: ['periodic'] }),
    ]

    expect(
      getFormFieldsForMaterial(fields, 'book').map((f) => f.datafield),
    ).toEqual(['100', '650'])
  })

  it('requires a non-blank title proper in the form', () => {
    expect(hasTitle(fromMarcJson({ '245': [{ a: ['Iracema'] }] }))).toBe(true)
    expect(hasTitle(fromMarcJson({ '245': [{ a: ['  '] }] }))).toBe(false)
    expect(hasTitle(fromMarcJson({ '100': [{ a: ['Alencar'] }] }))).toBe(false)
  })

  it.each([
    ['245 10|aIracema', true],
    ['245 10$aIracema', true],
    ['245 10|6880-01|aIracema', true],
    ['245 10|bsubtítulo', false],
    ['245 10|a   ', false],
    ['100 1_|aAlencar, José de', false],
    ['', false],
  ])('finds a title proper in MARC %j: %s', (marc, expected) => {
    expect(marcHasTitle(`000 00000nam\n${marc}`)).toBe(expected)
  })

  it('keeps filled fields on screen that the material does not list', () => {
    const editionField = field({ datafield: '250', sortOrder: 250 })
    const values = {
      controlfields: {},
      datafields: {
        '250': [{ subfields: { a: ['2. ed.'] } }],
        '650': [{ subfields: { a: [''] } }],
      },
    }

    expect(
      withFilledFields(
        [titleField],
        [titleField, editionField, subjectField],
        values,
      ).map((f) => f.datafield),
    ).toEqual(['245', '250'])
  })
})
