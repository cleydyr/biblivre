import type { RecordDatabase, RecordRepresentation } from '../cataloging/types'
import type { Holding } from '../search/response-types'
import type { NonSuccessfulResponse, SuccessfulResponse } from '../types'

import type { HOLDING_AVAILABILITIES } from './constants'

export type HoldingAvailability = (typeof HOLDING_AVAILABILITIES)[number]

export type HoldingPayload = {
  /** {@link NEW_RECORD_ID} to create a holding. */
  id: number
  /** The bibliographic record the holding belongs to. */
  recordId: number
  from: RecordRepresentation
  data: string
  availability: HoldingAvailability
  /** Database of the bibliographic record. */
  database: RecordDatabase
}

/** `list.data` is left out when the record has no holdings. */
export type HoldingListResponse =
  (SuccessfulResponse & { list: { data?: Holding[] } }) | NonSuccessfulResponse

export type HoldingResponse =
  | (SuccessfulResponse & { data: Holding; message?: string })
  | NonSuccessfulResponse

/**
 * Copies to generate at once, as the legacy "automatic holding" form sent
 * them. Either `volumeNumber` (every copy is that volume) or `volumeCount`
 * (copies of volumes 1 to n) may be given, not both.
 */
export type AutomaticHoldingPayload = {
  recordId: number
  database: RecordDatabase
  /** Copies of each volume. */
  holdingCount: number
  volumeNumber?: number
  volumeCount?: number
  library: string
  acquisitionType: string
  acquisitionDate: string
}
