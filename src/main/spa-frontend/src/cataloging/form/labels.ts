import {
  getLegacyIndicatorTranslation,
  getLegacyIndicatorValueTranslation,
  getLegacyMarcDatafieldTranslation,
  getLegacySubfieldTranslation,
} from '../../legacy_translations/lib'

import type {
  Digit,
  MarcDatafield,
  MarcSubfield,
} from '../../api-helpers/search/response-types'
import type { CataloguingFormField } from '../../cataloguing-form-fields/types'
import type { MarcRecordType } from '../../legacy_translations/lib'

const MISSING = 'No translation found'

// Form fields come from the customizable form definition, so tags, subfield
// codes and indicator values are plain strings rather than the narrow MARC
// types the translation helpers are typed with.

export function datafieldLabel(
  tag: string,
  recordType: MarcRecordType = 'bibliographic',
): string {
  const label = getLegacyMarcDatafieldTranslation(
    tag as MarcDatafield,
    recordType,
  )

  return label === MISSING ? tag : label
}

export function subfieldLabel(
  tag: string,
  code: string,
  recordType: MarcRecordType = 'bibliographic',
): string {
  const label = getLegacySubfieldTranslation(
    tag as MarcDatafield,
    code as MarcSubfield,
    recordType,
  )

  return label === MISSING ? `$${code}` : label
}

export function indicatorLabel(
  tag: string,
  indicator: 1 | 2,
  recordType: MarcRecordType = 'bibliographic',
): string {
  const label = getLegacyIndicatorTranslation(
    tag as MarcDatafield,
    indicator,
    recordType,
  )

  return label === MISSING ? `#${indicator}` : label
}

export function indicatorValueLabel(
  tag: string,
  indicator: 1 | 2,
  value: string,
  recordType: MarcRecordType = 'bibliographic',
): string {
  const label = getLegacyIndicatorValueTranslation(
    tag as MarcDatafield,
    indicator,
    value as Digit,
    recordType,
  )

  return label === MISSING ? value : label
}

/** Whether a field matches a filter typed as a tag prefix or part of its name. */
export function matchesFilter(
  field: CataloguingFormField,
  filter: string,
  recordType: MarcRecordType = 'bibliographic',
): boolean {
  const normalized = normalize(filter.trim())

  if (normalized === '') {
    return true
  }

  return (
    field.datafield.startsWith(normalized) ||
    normalize(datafieldLabel(field.datafield, recordType)).includes(normalized)
  )
}

function normalize(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
}
