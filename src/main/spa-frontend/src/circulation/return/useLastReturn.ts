import { useRef, useState } from 'react'
import { useIntl } from 'react-intl'

import {
  useAdjustLendingFineMutation,
  usePayLendingFineMutation,
  useUndoLendingReturnMutation,
} from '../../api-helpers/lending/hooks'
import { useToasts } from '../../toasts/useToasts'

import type {
  HoldingLendingBag,
  ReservationInfo,
} from '../../api-helpers/circulation/response-types'

export type LastReturnState = {
  holdingLendingBag: HoldingLendingBag
  undoAvailableUntil?: number
  nextReservation?: ReservationInfo
}

type Options = {
  /** Called with the reopened lending once the server confirms the undo. */
  onUndone: (bag: HoldingLendingBag) => void
  /** Called after a fine is paid, waived or adjusted. */
  onFineChanged?: (userId: number | undefined) => void
}

/**
 * The last Return and what staff may still do about it (ADR-0001): undo it,
 * or pay, waive or adjust its Fine. Shared by the Return and Lending screens.
 */
const useLastReturn = ({ onUndone, onFineChanged }: Options) => {
  const { formatMessage } = useIntl()
  const { addToast, showToast } = useToasts()
  const messageCount = useRef(0)

  const [lastReturn, setLastReturn] = useState<LastReturnState | null>(null)
  const [adjustFineId, setAdjustFineId] = useState<number | null>(null)
  const [adjustValue, setAdjustValue] = useState('')

  const undoMutation = useUndoLendingReturnMutation()
  const payFineMutation = usePayLendingFineMutation()
  const adjustFineMutation = useAdjustLendingFineMutation()

  const fineUserId = lastReturn?.holdingLendingBag.lending?.userId

  const showServerMessage = (
    success: boolean,
    message?: string,
    fallbackSuccess?: string,
    fallbackError?: string,
    text?: string,
  ) => {
    // Queued returns finish back to back: a later success must not hide an
    // earlier failure, so messages stack instead of replacing each other.
    const id = `circulation-return-${Date.now()}-${messageCount.current++}`

    if (success) {
      addToast({
        id,
        title: message ?? fallbackSuccess ?? '',
        color: 'success',
        iconType: 'check',
      })

      return
    }

    addToast({
      id,
      title: message ?? fallbackError ?? '',
      text,
      color: 'danger',
      iconType: 'warning',
    })
  }

  const onUndo = async () => {
    if (!lastReturn?.holdingLendingBag.lending) {
      return
    }

    const lendingId = lastReturn.holdingLendingBag.lending.id
    const response = await undoMutation.mutateAsync(lendingId)
    if (!response.success) {
      showServerMessage(
        false,
        response.message,
        undefined,
        formatMessage({
          defaultMessage: 'Não foi possível desfazer',
          id: 'circulation.return.error.undo_failed',
        }),
      )
      return
    }

    showServerMessage(
      true,
      response.message,
      formatMessage({
        defaultMessage: 'Devolução desfeita',
        id: 'circulation.return.success.undone',
      }),
    )
    // Another return may be on screen by now; its undo must stay available.
    setLastReturn((current) =>
      current?.holdingLendingBag.lending?.id === lendingId ? null : current,
    )
    onUndone(response.data)
  }

  const onPayFine = async (fineId: number, exempt = false) => {
    const response = await payFineMutation.mutateAsync({ fineId, exempt })
    if (!response.success) {
      showServerMessage(
        false,
        response.message,
        undefined,
        formatMessage({
          defaultMessage: 'Falha ao atualizar multa',
          id: 'circulation.return.error.fine_update_failed',
        }),
      )
      return
    }
    showServerMessage(
      true,
      response.message,
      exempt
        ? formatMessage({
            defaultMessage: 'Multa dispensada',
            id: 'circulation.return.success.fine_waived',
          })
        : formatMessage({
            defaultMessage: 'Multa paga',
            id: 'circulation.return.success.fine_paid',
          }),
    )
    onFineChanged?.(fineUserId)
    setLastReturn((prev) => {
      const fine = prev?.holdingLendingBag.lendingFine
      if (!prev || fine?.id !== fineId) {
        return prev
      }
      return {
        ...prev,
        holdingLendingBag: {
          ...prev.holdingLendingBag,
          lendingFine: {
            ...fine,
            payment: new Date().toISOString() as typeof fine.payment,
            value: exempt ? 0 : fine.value,
          },
        },
      }
    })
  }

  const onAdjustFine = async () => {
    if (adjustFineId === null) {
      return
    }
    const fineId = adjustFineId
    const value = Number(adjustValue.replace(',', '.'))
    if (Number.isNaN(value) || value < 0) {
      showToast({
        id: `circulation-return-invalid-fine-${Date.now()}`,
        title: formatMessage({
          defaultMessage: 'Valor inválido',
          id: 'circulation.return.error.invalid_fine_value',
        }),
        color: 'danger',
        iconType: 'warning',
      })
      return
    }

    const response = await adjustFineMutation.mutateAsync({
      fineId,
      value,
    })
    if (!response.success) {
      showServerMessage(
        false,
        response.message,
        undefined,
        formatMessage({
          defaultMessage: 'Falha ao ajustar multa',
          id: 'circulation.return.error.fine_adjust_failed',
        }),
      )
      return
    }

    showServerMessage(
      true,
      response.message,
      formatMessage({
        defaultMessage: 'Multa ajustada',
        id: 'circulation.return.success.fine_adjusted',
      }),
    )
    onFineChanged?.(fineUserId)
    setLastReturn((prev) =>
      prev?.holdingLendingBag.lendingFine?.id === fineId
        ? {
            ...prev,
            holdingLendingBag: {
              ...prev.holdingLendingBag,
              lendingFine: {
                ...prev.holdingLendingBag.lendingFine,
                value,
              },
            },
          }
        : prev,
    )
    setAdjustFineId((current) => (current === fineId ? null : current))
  }

  const isBusy =
    undoMutation.isPending ||
    payFineMutation.isPending ||
    adjustFineMutation.isPending

  const undoStillAvailable =
    lastReturn?.undoAvailableUntil !== undefined &&
    Date.now() < lastReturn.undoAvailableUntil

  return {
    lastReturn,
    setLastReturn,
    showServerMessage,
    isBusy,
    undoStillAvailable,
    adjustFineId,
    setAdjustFineId,
    adjustValue,
    setAdjustValue,
    onUndo,
    onPayFine,
    onAdjustFine,
  }
}

export default useLastReturn
