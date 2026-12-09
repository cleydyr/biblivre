import type { OpenResult } from '../search/response-types'
import type { BibliographicMaterial } from '../search/types'
import type { NonSuccessfulResponse, SuccessfulResponse } from '../types'

import type { RECORD_DATABASES } from './constants'

export type RecordDatabase = (typeof RECORD_DATABASES)[number]

/** A material type a record can actually have (`all` is a search filter only). */
export type CatalogingMaterialType = Exclude<BibliographicMaterial, 'all'>

/**
 * Representation the record data is sent in. Mirrors the lowercase values of
 * `biblivre.cataloging.RecordConvertion` used by the bibliographic module:
 * `form` is the MARC-in-JSON object, `marc` the human-readable MARC text.
 */
export type RecordRepresentation = 'form' | 'marc'

export type RecordPayload = {
  /** {@link NEW_RECORD_ID} to create a record. */
  id: number
  from: RecordRepresentation
  data: string
  materialType: CatalogingMaterialType
  database: RecordDatabase
}

export type SaveRecordResponse =
  | (SuccessfulResponse & { data: OpenResult; message?: string })
  | NonSuccessfulResponse

export type ConvertRecordResponse =
  (SuccessfulResponse & { data: OpenResult }) | NonSuccessfulResponse

export type MessageResponse =
  (SuccessfulResponse & { message?: string }) | NonSuccessfulResponse

export type ItemCountResponse =
  (SuccessfulResponse & { count: number }) | NonSuccessfulResponse

/** Mirrors `biblivre.marc.MarcDiagnostic`. */
export type MarcDiagnostic = {
  /** 1-based line number. */
  line: number
  /** 0-based column where the problem starts in the line. */
  from: number
  /** 0-based column just past where it ends. */
  to: number
  /** `error` keeps the record from being saved; `warning` is saved, altered. */
  severity: 'error' | 'warning'
  code: MarcDiagnosticCode
  /** Extra detail some messages need, such as the expected delimiter. */
  argument?: string
}

export type MarcDiagnosticCode =
  | 'line_ignored'
  | 'invalid_tag'
  | 'missing_tag_separator'
  | 'empty_leader'
  | 'invalid_leader_length'
  | 'missing_indicators'
  | 'invalid_indicator'
  | 'empty_datafield'
  | 'text_before_subfield'
  | 'mixed_subfield_delimiter'
  | 'empty_subfield'
  | 'invalid_subfield_code'

export type ValidateMarcResponse =
  | (SuccessfulResponse & { diagnostics: MarcDiagnostic[] })
  | NonSuccessfulResponse
