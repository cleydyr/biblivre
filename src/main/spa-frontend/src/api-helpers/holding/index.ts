import { fetchJSONFromLegacyEndpoint } from '..'

import {
  CATALOGING_HOLDING_MODULE,
  HOLDING_ACTIONS,
  HOLDING_MATERIAL_TYPE,
} from './constants'

import type { MessageResponse } from '../cataloging/types'

import type {
  AutomaticHoldingPayload,
  HoldingListResponse,
  HoldingPayload,
  HoldingResponse,
} from './types'

function toHoldingParams({
  id,
  recordId,
  from,
  data,
  availability,
  database,
}: HoldingPayload) {
  return {
    id: String(id),
    record_id: String(recordId),
    from,
    data,
    availability,
    material_type: HOLDING_MATERIAL_TYPE,
    database,
  }
}

/** Holdings of a bibliographic record. */
export function listHoldings(recordId: number): Promise<HoldingListResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_HOLDING_MODULE,
    action: HOLDING_ACTIONS.LIST,
    record_id: String(recordId),
  })
}

/** Creates (id 0) or updates a holding. */
export function saveHolding(payload: HoldingPayload): Promise<HoldingResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_HOLDING_MODULE,
    action: HOLDING_ACTIONS.SAVE,
    ...toHoldingParams(payload),
  })
}

/** Parses holding data without saving it, to switch between form and MARC. */
export function convertHolding(
  payload: HoldingPayload,
): Promise<HoldingResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_HOLDING_MODULE,
    action: HOLDING_ACTIONS.CONVERT,
    ...toHoldingParams(payload),
  })
}

/** Deletes a holding for good: holdings have no trash. */
export function deleteHolding(id: number): Promise<MessageResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_HOLDING_MODULE,
    action: HOLDING_ACTIONS.DELETE,
    id: String(id),
  })
}

/**
 * Generates holdings in one go, with shelf location taken from the record
 * and the acquisition details in 541. Answers with the record's holdings.
 */
export function createAutomaticHoldings({
  recordId,
  database,
  holdingCount,
  volumeNumber,
  volumeCount,
  library,
  acquisitionType,
  acquisitionDate,
}: AutomaticHoldingPayload): Promise<HoldingListResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_HOLDING_MODULE,
    action: HOLDING_ACTIONS.CREATE_AUTOMATIC,
    record_id: String(recordId),
    database,
    holding_count: String(holdingCount),
    ...(volumeNumber !== undefined && {
      holding_volume_number: String(volumeNumber),
    }),
    ...(volumeCount !== undefined && {
      holding_volume_count: String(volumeCount),
    }),
    holding_library: library,
    holding_acquisition_type: acquisitionType,
    holding_acquisition_date: acquisitionDate,
  })
}
