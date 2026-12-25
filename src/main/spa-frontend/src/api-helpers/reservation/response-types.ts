import type {
  ReservationBag,
  ReservationInfo,
  User,
} from '../circulation/response-types'
import type {
  BibliographicRecord,
  IndexingGroup,
  IndexingGroupCount,
} from '../search/response-types'
import type {
  MaybeSuccessfulResponse,
  NonSuccessfulResponse,
  PaginatedResponsePayload,
  SuccessfulPaginatedResponsePayload,
} from '../types'

/**
 * A reader with their active reservations (Java `ReservationListDTO`). The
 * legacy serializer omits empty lists.
 */
export type ReservationReader = {
  id: number
  user: User
  reservationInfoList?: ReservationBag[]
}

export type ReservationReaderSearchResponse =
  PaginatedResponsePayload<ReservationReader>

export type ReservationSelfOpenResponse = MaybeSuccessfulResponse<
  { data: ReservationReader },
  /** Sent, as false, only when the login has no reader record. */
  { has_reader?: false }
>

/** Fields without a value in the MARC record are omitted. */
export type ReservableRecord = Pick<BibliographicRecord, 'id'> &
  Partial<Omit<BibliographicRecord, 'id'>> & {
    /** Who reserved the record; only staff searches carry it. */
    reservationInfo?: ReservationInfo[]
  }

export type SuccessfulReservationRecordSearchResponse =
  SuccessfulPaginatedResponsePayload<ReservableRecord> & {
    search: { indexing_group_count?: IndexingGroupCount[] }
    indexing_groups?: IndexingGroup[]
  }

export type ReservationRecordSearchResponse =
  SuccessfulReservationRecordSearchResponse | NonSuccessfulResponse

export type ReservationReserveResponse = MaybeSuccessfulResponse<{
  data: ReservationBag
  message?: string
}>

export type ReservationDeleteResponse = MaybeSuccessfulResponse<{
  message?: string
}>
