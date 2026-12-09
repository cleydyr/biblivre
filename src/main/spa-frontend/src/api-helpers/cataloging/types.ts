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
