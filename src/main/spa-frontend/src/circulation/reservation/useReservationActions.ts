import { useIntl } from 'react-intl'

import {
  useDeleteReservationMutation,
  useRefreshReservations,
  useReserveMutation,
} from '../../api-helpers/reservation/hooks'
import { useToasts } from '../../toasts/useToasts'

import type { ReservationBag } from '../../api-helpers/circulation/response-types'
import type { ReservableRecord } from '../../api-helpers/reservation/response-types'
import type { ReservationScope } from '../../api-helpers/reservation/types'

type Outcome = { success: boolean; message?: string }

// Refusals carry a reason to read, so they stay longer than confirmations.
const FAILURE_TOAST_LIFETIME_MS = 30_000

/**
 * Reserves and cancels, reports the outcome in a toast and reloads what
 * changed. The backend's own message is preferred, as it names the reason.
 */
const useReservationActions = (
  scope: ReservationScope,
  refreshRecords: () => Promise<void>,
) => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()
  const refreshReservations = useRefreshReservations()
  const reserveMutation = useReserveMutation()
  const deleteMutation = useDeleteReservationMutation(scope)

  const notify = ({ success, message }: Outcome, fallback: string) => {
    showToast({
      id: `circulation-reservation-${Date.now()}`,
      title: message || fallback,
      color: success ? 'success' : 'danger',
      iconType: success ? 'check' : 'error',
      ...(success ? {} : { toastLifeTimeMs: FAILURE_TOAST_LIFETIME_MS }),
    })
  }

  const refresh = async () => {
    await Promise.all([refreshReservations(), refreshRecords()])
  }

  /** `userId` names the reader when staff reserve for them. */
  const reserve = async (record: ReservableRecord, userId?: number) => {
    // A server fault rejects the mutation; the page reports it like a refusal.
    const outcome: Outcome = await reserveMutation
      .mutateAsync({ recordId: record.id, userId })
      .catch(() => ({ success: false }))

    notify(
      outcome,
      outcome.success
        ? formatMessage({
            defaultMessage: 'Reserva efetuada com sucesso',
            id: 'circulation.reservation.toast.reserved',
          })
        : formatMessage({
            defaultMessage: 'Falha ao reservar a obra',
            id: 'circulation.reservation.toast.reserve_failed',
          }),
    )

    if (outcome.success) {
      await refresh()
    }
  }

  /** Resolves to whether the reservation is gone. */
  const cancel = async ({ reservation }: ReservationBag) => {
    const outcome: Outcome = await deleteMutation
      .mutateAsync(reservation.id)
      .catch(() => ({ success: false }))

    if (outcome.success) {
      await refresh()
    }

    notify(
      outcome,
      outcome.success
        ? formatMessage({
            defaultMessage: 'Reserva excluída com sucesso',
            id: 'circulation.reservation.toast.cancelled',
          })
        : formatMessage({
            defaultMessage: 'Falha ao excluir a reserva',
            id: 'circulation.reservation.toast.cancel_failed',
          }),
    )

    return outcome.success
  }

  return {
    reserve,
    cancel,
    isReserving: reserveMutation.isPending,
  }
}

export default useReservationActions
