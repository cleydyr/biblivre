import translations from './pt-br.json'

import type {
  Digit,
  FieldIndicatorIndex,
  MarcDatafield,
  MarcField,
  MarcSubfield,
} from '../api-helpers/search/response-types'

export function getLegacyTranslation(key: keyof typeof translations) {
  return translations[key]
}

export function getLegacyBibliographicIndexingGroupTranslation(
  translationKey: string,
) {
  const key =
    `cataloging.bibliographic.indexing_groups.${translationKey}` as keyof typeof translations

  if (key in translations) {
    return translations[key]
  }

  return translationKey
}

export function getLegacyUserFieldTranslation(fieldKey: string) {
  const customKey =
    `circulation.custom.user_field.${fieldKey}` as keyof typeof translations

  if (customKey in translations) {
    return translations[customKey]
  }

  const key = `circulation.user_field.${fieldKey}` as keyof typeof translations

  if (key in translations) {
    return translations[key]
  }

  return fieldKey
}

/** Kind of MARC record a field belongs to; it picks the translation keys. */
export type MarcRecordType = 'bibliographic' | 'holding'

export function getLegacyMarcDatafieldTranslation(
  field: MarcField,
  recordType: MarcRecordType = 'bibliographic',
) {
  // Libraries can relabel bibliographic fields only.
  const customKey = `cataloging.tab.record.custom.field_label.biblio_${field}`

  if (recordType === 'bibliographic' && customKey in translations) {
    return translations[customKey as keyof typeof translations]
  }

  const key = `marc.${recordType}.datafield.${field}`

  if (key in translations) {
    return translations[key as keyof typeof translations]
  }

  return 'No translation found'
}

export function getLegacySubfieldTranslation(
  datafield: MarcDatafield,
  subfield: MarcSubfield,
  recordType: MarcRecordType = 'bibliographic',
) {
  const key = `marc.${recordType}.datafield.${datafield}.subfield.${subfield}`

  if (key in translations) {
    return translations[key as keyof typeof translations]
  }

  return 'No translation found'
}

export function getLegacyIndicatorTranslation(
  datafield: MarcDatafield,
  indicator: FieldIndicatorIndex,
  recordType: MarcRecordType = 'bibliographic',
) {
  const key = `marc.${recordType}.datafield.${datafield}.indicator.${indicator}`

  if (key in translations) {
    return translations[key as keyof typeof translations]
  }

  return 'No translation found'
}

export function getLegacyIndicatorValueTranslation(
  datafield: MarcDatafield,
  indicator: FieldIndicatorIndex,
  value: Digit,
  recordType: MarcRecordType = 'bibliographic',
) {
  const key = `marc.${recordType}.datafield.${datafield}.indicator.${indicator}.${value}`

  if (key in translations) {
    return translations[key as keyof typeof translations]
  }

  return 'No translation found'
}
