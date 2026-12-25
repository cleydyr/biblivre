import './registry'

import { buildSearchParameters } from '../search/lib'
import { fetchJSONFromLegacyEndpoint } from '..'

import type {
  ReservationDeleteResponse,
  ReservationReaderSearchResponse,
  ReservationRecordSearchResponse,
  ReservationReserveResponse,
  ReservationSelfOpenResponse,
} from './response-types'
import type {
  ReservationReaderSearchPayload,
  ReservationRecordPagePayload,
  ReservationRecordSearchPayload,
  ReservationScope,
} from './types'

const MODULE = 'circulation.reservation'

/** Reader search for staff; each row carries the reader's reservations. */
export const searchReadersForReservation = async ({
  query,
  field = '',
  page,
}: ReservationReaderSearchPayload): Promise<ReservationReaderSearchResponse> => {
  return fetchJSONFromLegacyEndpoint({
    module: MODULE,
    action: 'user_search',
    search_parameters: JSON.stringify({ mode: 'simple', field, query }),
    ...(page === undefined ? {} : { page: String(page) }),
  })
}

/** The signed-in reader with their own reservations. */
export const openOwnReservations =
  async (): Promise<ReservationSelfOpenResponse> => {
    return fetchJSONFromLegacyEndpoint({
      module: MODULE,
      action: 'self_open',
    })
  }

export const searchRecordsForReservation = async (
  scope: ReservationScope,
  { query, materialType, reservedOnly }: ReservationRecordSearchPayload,
): Promise<ReservationRecordSearchResponse> => {
  const searchParameters = JSON.parse(
    buildSearchParameters(
      materialType,
      query === '' ? undefined : { query },
      undefined,
    ),
  )

  return fetchJSONFromLegacyEndpoint({
    module: MODULE,
    action: scope === 'self' ? 'self_search' : 'search',
    search_parameters: JSON.stringify({
      ...searchParameters,
      reserved_only: reservedOnly,
    }),
  })
}

export const paginateRecordsForReservation = async (
  scope: ReservationScope,
  { searchId, page, sort, indexingGroup }: ReservationRecordPagePayload,
): Promise<ReservationRecordSearchResponse> => {
  return fetchJSONFromLegacyEndpoint({
    module: MODULE,
    action: scope === 'self' ? 'self_paginate' : 'paginate',
    search_id: String(searchId),
    page: String(page),
    indexing_group: String(indexingGroup),
    ...(sort === undefined ? {} : { sort: String(sort) }),
  })
}

export const reserveRecordForReader = async ({
  recordId,
  userId,
}: {
  recordId: number
  userId: number
}): Promise<ReservationReserveResponse> => {
  return fetchJSONFromLegacyEndpoint({
    module: MODULE,
    action: 'reserve',
    record_id: String(recordId),
    user_id: String(userId),
  })
}

/** Reserves for the signed-in reader, whom the backend takes from the session. */
export const reserveRecordForSelf = async (
  recordId: number,
): Promise<ReservationReserveResponse> => {
  return fetchJSONFromLegacyEndpoint({
    module: MODULE,
    action: 'self_reserve',
    record_id: String(recordId),
  })
}

export const deleteReservation = async (
  scope: ReservationScope,
  reservationId: number,
): Promise<ReservationDeleteResponse> => {
  return fetchJSONFromLegacyEndpoint({
    module: MODULE,
    action: scope === 'self' ? 'self_delete' : 'delete',
    id: String(reservationId),
  })
}
