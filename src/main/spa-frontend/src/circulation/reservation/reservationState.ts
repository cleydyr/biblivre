import type { User } from '../../api-helpers/circulation/response-types'
import type { ReservationReader } from '../../api-helpers/reservation/response-types'

/** Why nothing can be reserved right now. */
export type ReserveBlockReason =
  'no_reader' | 'blocked_reader' | 'limit_reached'

const isUserBlocked = ({ status }: User) =>
  status === 'blocked' || status === 'inactive'

/**
 * Mirrors `ReservationBO.checkReservation` so the page can explain a refusal
 * up front. The backend stays the authority; an unknown limit never blocks.
 */
export const getReserveBlockReason = (
  reader: ReservationReader | null | undefined,
  reservationLimit: number | undefined,
): ReserveBlockReason | null => {
  if (!reader) {
    return 'no_reader'
  }

  if (isUserBlocked(reader.user)) {
    return 'blocked_reader'
  }

  if (
    reservationLimit !== undefined &&
    (reader.reservationInfoList ?? []).length >= reservationLimit
  ) {
    return 'limit_reached'
  }

  return null
}
