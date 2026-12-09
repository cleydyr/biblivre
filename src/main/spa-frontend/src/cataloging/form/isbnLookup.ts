import { emptyOccurrence, hasValues } from './model'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'
import type { MarcDatafield } from '../../generated-sources'

import type { DatafieldOccurrence, RecordFormValues } from './model'

/** Digits and a check-digit X only, the way the server normalizes it. */
export function normalizeIsbn(raw: string): string {
  return raw.toUpperCase().replaceAll(/[^0-9X]/g, '')
}

/** A quick shape check; the server validates the check digit. */
export function looksLikeIsbn(normalized: string): boolean {
  return /^(\d{9}[\dX]|\d{13})$/.test(normalized)
}

/** The first ISBN (020 $a) typed in the form, used when the lookup box is empty. */
export function firstIsbnInForm(values: RecordFormValues): string {
  for (const occurrence of values.datafields['020'] ?? []) {
    const subfieldA = 'a' in occurrence.subfields ? occurrence.subfields.a : []
    const isbn = subfieldA.find((value) => value.trim() !== '')

    if (isbn) {
      return isbn.trim()
    }
  }

  return ''
}

/**
 * The looked-up datafields grouped by tag. Blank indicators take the form's
 * default for the field, as the legacy form did, so a select never shows an
 * option it does not have.
 */
export function lookupToOccurrences(
  datafields: MarcDatafield[],
  formFields: CataloguingFormField[],
): Record<string, DatafieldOccurrence[]> {
  const byTag: Record<string, DatafieldOccurrence[]> = {}

  for (const datafield of datafields) {
    const field = formFields.find(
      (candidate) => candidate.datafield === datafield.tag,
    )
    const occurrence: DatafieldOccurrence = field
      ? emptyOccurrence(field)
      : { subfields: {} }

    for (const indicator of ['ind1', 'ind2'] as const) {
      if (datafield[indicator].trim() !== '') {
        occurrence[indicator] = datafield[indicator]
      }
    }

    for (const { code, value } of datafield.subfields) {
      occurrence.subfields[code] = [
        ...(occurrence.subfields[code] ?? []),
        value,
      ]
    }

    byTag[datafield.tag] = [...(byTag[datafield.tag] ?? []), occurrence]
  }

  return byTag
}

/** Tags the lookup would replace that already have values, in tag order. */
export function filledTagsToReplace(
  values: RecordFormValues,
  lookup: Record<string, DatafieldOccurrence[]>,
): string[] {
  return Object.keys(lookup)
    .filter((tag) => (values.datafields[tag] ?? []).some(hasValues))
    .sort((a, b) => a.localeCompare(b))
}

/**
 * Replaces every occurrence of each looked-up tag; tags the lookup did not
 * return are left as they are.
 */
export function applyIsbnLookup(
  values: RecordFormValues,
  lookup: Record<string, DatafieldOccurrence[]>,
): RecordFormValues {
  return { ...values, datafields: { ...values.datafields, ...lookup } }
}
