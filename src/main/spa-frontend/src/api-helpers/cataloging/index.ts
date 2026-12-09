import { fetchJSONFromLegacyEndpoint } from '..'

import { ACTIONS, CATALOGING_BIBLIOGRAPHIC_MODULE } from './constants'

import type {
  ConvertRecordResponse,
  ItemCountResponse,
  MessageResponse,
  RecordDatabase,
  RecordPayload,
  SaveRecordResponse,
  ValidateMarcResponse,
} from './types'

function toRecordParams({
  id,
  from,
  data,
  materialType,
  database,
}: RecordPayload) {
  return {
    id: String(id),
    from,
    data,
    material_type: materialType,
    database,
  }
}

/** Creates (id 0) or updates a bibliographic record. */
export function saveBibliographicRecord(
  payload: RecordPayload,
): Promise<SaveRecordResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_BIBLIOGRAPHIC_MODULE,
    action: ACTIONS.SAVE,
    ...toRecordParams(payload),
  })
}

/**
 * Parses record data without saving it. The response carries both the
 * MARC-in-JSON (`json`) and human-readable MARC (`marc`) representations, so
 * it is how the editor switches between the form and the MARC tab.
 */
export function convertBibliographicRecord(
  payload: RecordPayload,
): Promise<ConvertRecordResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_BIBLIOGRAPHIC_MODULE,
    action: ACTIONS.CONVERT,
    ...toRecordParams(payload),
  })
}

/**
 * Checks human-readable MARC without converting or saving it. The server
 * answers with the lines `convert` and `save` would reject or misread.
 */
export function validateBibliographicMarc(
  marc: string,
): Promise<ValidateMarcResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_BIBLIOGRAPHIC_MODULE,
    action: ACTIONS.VALIDATE,
    data: marc,
  })
}

/**
 * Deletes a record. The server moves records outside the trash to the trash
 * and deletes records already in the trash for good; `database` must be the
 * one the record is currently in.
 */
export function deleteBibliographicRecord(
  id: number,
  database: RecordDatabase,
): Promise<MessageResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_BIBLIOGRAPHIC_MODULE,
    action: ACTIONS.DELETE,
    id: String(id),
    database,
  })
}

export function moveBibliographicRecords(
  ids: number[],
  database: RecordDatabase,
): Promise<MessageResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_BIBLIOGRAPHIC_MODULE,
    action: ACTIONS.MOVE_RECORDS,
    id_list: ids.join(','),
    database,
  })
}

export function countBibliographicRecords(
  database: RecordDatabase,
): Promise<ItemCountResponse> {
  return fetchJSONFromLegacyEndpoint({
    module: CATALOGING_BIBLIOGRAPHIC_MODULE,
    action: ACTIONS.ITEM_COUNT,
    database,
  })
}
