import { useCallback, useEffect, useRef, useState } from 'react'
import { useIntl } from 'react-intl'

import {
  useLendingHoldingSearchMutation,
  usePrintLendingReceiptMutation,
  useReturnLendingImmediateMutation,
} from '../../api-helpers/lending/hooks'

import useLastReturn from './useLastReturn'

import type { HoldingLendingBag } from '../../api-helpers/circulation/response-types'

export type ReturnSlipItem = {
  lendingId: number
  bag: HoldingLendingBag
  returnedAt: number
}

/**
 * Auto-Return only when the query uniquely identifies a Holding by accession
 * number or holding id — not by title/author hits.
 */
export function findUniqueHoldingIdentifierMatch(
  query: string,
  holdingLendingBags: HoldingLendingBag[],
): HoldingLendingBag | null {
  const normalizedQuery = query.trim()
  if (!normalizedQuery || holdingLendingBags.length === 0) {
    return null
  }

  const byAccession = holdingLendingBags.filter(
    (bag) =>
      bag.holding.accession_number.toLowerCase() ===
      normalizedQuery.toLowerCase(),
  )
  if (byAccession.length === 1) {
    return byAccession[0]
  }

  if (isHoldingId(normalizedQuery)) {
    const holdingId = Number(normalizedQuery)
    const holdingsWithGivenId = holdingLendingBags.filter(
      (bag) => bag.holding.id === holdingId,
    )
    if (holdingsWithGivenId.length === 1) {
      return holdingsWithGivenId[0]
    }
  }

  return null
}

const isHoldingId = (value: string) => /^\d+$/.test(value)

const useCirculationReturn = () => {
  const { formatMessage } = useIntl()
  const searchInputRef = useRef<HTMLInputElement>(null)

  const [query, setQuery] = useState('')
  const [results, setResults] = useState<HoldingLendingBag[] | null>(null)
  const [slip, setSlip] = useState<ReturnSlipItem[]>([])

  const searchMutation = useLendingHoldingSearchMutation()
  const returnMutation = useReturnLendingImmediateMutation()
  const printReceiptMutation = usePrintLendingReceiptMutation()

  const focusSearch = useCallback(() => {
    searchInputRef.current?.focus()
    searchInputRef.current?.select()
  }, [])

  useEffect(() => {
    focusSearch()
  }, [focusSearch])

  const {
    isBusy: isLastReturnBusy,
    setLastReturn,
    showServerMessage,
    ...lastReturnState
  } = useLastReturn({
    onUndone: ({ lending }) => {
      setSlip((prev) => prev.filter((item) => item.lendingId !== lending?.id))
      focusSearch()
    },
  })

  const onSearch = async (searchQuery = query) => {
    const trimmed = searchQuery.trim()
    if (!trimmed) {
      return
    }

    const response = await searchMutation.mutateAsync({ query: trimmed })
    if (!response.success) {
      setResults([])
      showServerMessage(
        false,
        response.message,
        undefined,
        formatMessage({
          defaultMessage: 'Nenhum exemplar encontrado',
          id: 'circulation.return.search.empty',
        }),
      )
      focusSearch()
      return
    }

    const data = response.search.data
    setResults(data)

    const uniqueBag = findUniqueHoldingIdentifierMatch(trimmed, data)
    if (uniqueBag?.lending && uniqueBag.lending.returnDate === undefined) {
      await onReturn(uniqueBag.lending.id)
    } else {
      focusSearch()
    }
  }

  const onReturn = async (lendingId: number) => {
    const response = await returnMutation.mutateAsync(lendingId)
    if (!response.success) {
      showServerMessage(
        false,
        response.message,
        undefined,
        formatMessage({
          defaultMessage: 'Falha na devolução',
          id: 'circulation.return.error.return_failed',
        }),
      )
      focusSearch()
      return
    }

    showServerMessage(
      true,
      response.message,
      formatMessage({
        defaultMessage: 'Devolução realizada',
        id: 'circulation.return.success.returned',
      }),
    )

    setLastReturn({
      holdingLendingBag: response.data,
      undoAvailableUntil: response.undo_available_until,
      nextReservation: response.next_reservation,
    })

    setSlip((prev) => [
      {
        lendingId,
        bag: response.data,
        returnedAt: Date.now(),
      },
      ...prev.filter((item) => item.lendingId !== lendingId),
    ])

    setQuery('')
    setResults(null)
    focusSearch()
  }

  const onPrintSlip = async () => {
    if (slip.length === 0) {
      return
    }
    const response = await printReceiptMutation.mutateAsync(
      slip.map((item) => item.lendingId),
    )
    if (!response.success) {
      showServerMessage(
        false,
        response.message,
        undefined,
        formatMessage({
          defaultMessage: 'Falha ao gerar recibo',
          id: 'circulation.return.error.receipt_failed',
        }),
      )
      return
    }

    const printWindow = window.open('', '_blank')
    if (printWindow) {
      printWindow.document.write(response.receipt)
      printWindow.document.close()
      printWindow.focus()
      printWindow.print()
    }
  }

  const onClearSlip = () => {
    setSlip([])
  }

  const isBusy =
    isLastReturnBusy ||
    searchMutation.isPending ||
    returnMutation.isPending ||
    printReceiptMutation.isPending

  return {
    query,
    setQuery,
    results,
    slip,
    ...lastReturnState,
    searchInputRef,
    isBusy,
    onSearch,
    onReturn,
    onPrintSlip,
    onClearSlip,
  }
}

export default useCirculationReturn
