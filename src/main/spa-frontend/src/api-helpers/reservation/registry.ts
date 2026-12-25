import type { ParametrizedLegacyEndpointPayload } from '../types'

type ReservationSearchPayload = ParametrizedLegacyEndpointPayload<
  'circulation.reservation',
  'search' | 'self_search',
  'search_parameters'
>

type ReservationPaginatePayload = ParametrizedLegacyEndpointPayload<
  'circulation.reservation',
  'paginate' | 'self_paginate',
  'search_id' | 'page' | 'indexing_group',
  'sort'
>

type ReservationUserSearchPayload = ParametrizedLegacyEndpointPayload<
  'circulation.reservation',
  'user_search',
  'search_parameters',
  'page'
>

type ReservationSelfOpenPayload = ParametrizedLegacyEndpointPayload<
  'circulation.reservation',
  'self_open'
>

type ReservationReservePayload = ParametrizedLegacyEndpointPayload<
  'circulation.reservation',
  'reserve',
  'record_id' | 'user_id'
>

type ReservationSelfReservePayload = ParametrizedLegacyEndpointPayload<
  'circulation.reservation',
  'self_reserve',
  'record_id'
>

type ReservationDeletePayload = ParametrizedLegacyEndpointPayload<
  'circulation.reservation',
  'delete' | 'self_delete',
  'id'
>

declare module '../../registry' {
  interface ParametrizedLegacyEndpointPayloadRegistry {
    ReservationSearchPayload: ReservationSearchPayload
    ReservationPaginatePayload: ReservationPaginatePayload
    ReservationUserSearchPayload: ReservationUserSearchPayload
    ReservationSelfOpenPayload: ReservationSelfOpenPayload
    ReservationReservePayload: ReservationReservePayload
    ReservationSelfReservePayload: ReservationSelfReservePayload
    ReservationDeletePayload: ReservationDeletePayload
  }
}
