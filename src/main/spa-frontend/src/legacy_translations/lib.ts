import bundledLabels from './pt-br.json'

import type {
  Digit,
  FieldIndicatorIndex,
  MarcDatafield,
  MarcField,
  MarcSubfield,
} from '../api-helpers/search/response-types'

export type LegacyLabelKey = keyof typeof bundledLabels

export type LegacyLabels = Partial<Record<string, string>>

/** Kind of MARC record a field belongs to; it picks the translation keys. */
export type MarcRecordType = 'bibliographic' | 'holding'

const MISSING = 'No translation found'

/**
 * Looks up the labels shared with the classic interface.
 *
 * `labels` comes from the server, in the session's language and with the
 * library's own wording. The Portuguese labels bundled with the app fill the
 * gaps, e.g. when the server cannot be reached.
 */
export function createLegacyTranslator(labels: LegacyLabels = {}) {
  const translations: LegacyLabels = { ...bundledLabels, ...labels }

  function getLegacyTranslation(key: LegacyLabelKey) {
    return translations[key] ?? key
  }

  function getLegacyBibliographicIndexingGroupTranslation(
    translationKey: string,
  ) {
    const key = `cataloging.bibliographic.indexing_groups.${translationKey}`

    return translations[key] ?? translationKey
  }

  function getLegacyUserFieldTranslation(fieldKey: string) {
    const customKey = `circulation.custom.user_field.${fieldKey}`

    const key = `circulation.user_field.${fieldKey}`

    return translations[customKey] ?? translations[key] ?? fieldKey
  }

  function getLegacyMarcDatafieldTranslation(
    field: MarcField,
    recordType: MarcRecordType = 'bibliographic',
  ) {
    // Libraries can relabel bibliographic fields only.
    const customKey = `cataloging.tab.record.custom.field_label.biblio_${field}`

    const customLabel =
      recordType === 'bibliographic' ? translations[customKey] : undefined

    const key = `marc.${recordType}.datafield.${field}`

    return customLabel ?? translations[key] ?? MISSING
  }

  function getLegacySubfieldTranslation(
    datafield: MarcDatafield,
    subfield: MarcSubfield,
    recordType: MarcRecordType = 'bibliographic',
  ) {
    const key = `marc.${recordType}.datafield.${datafield}.subfield.${subfield}`

    return translations[key] ?? MISSING
  }

  function getLegacyIndicatorTranslation(
    datafield: MarcDatafield,
    indicator: FieldIndicatorIndex,
    recordType: MarcRecordType = 'bibliographic',
  ) {
    const key = `marc.${recordType}.datafield.${datafield}.indicator.${indicator}`

    return translations[key] ?? MISSING
  }

  function getLegacyIndicatorValueTranslation(
    datafield: MarcDatafield,
    indicator: FieldIndicatorIndex,
    value: Digit,
    recordType: MarcRecordType = 'bibliographic',
  ) {
    const key = `marc.${recordType}.datafield.${datafield}.indicator.${indicator}.${value}`

    return translations[key] ?? MISSING
  }

  return {
    getLegacyTranslation,
    getLegacyBibliographicIndexingGroupTranslation,
    getLegacyUserFieldTranslation,
    getLegacyMarcDatafieldTranslation,
    getLegacySubfieldTranslation,
    getLegacyIndicatorTranslation,
    getLegacyIndicatorValueTranslation,
  }
}

export type LegacyTranslator = ReturnType<typeof createLegacyTranslator>
