import { useCallback, useEffect, useRef, useState } from 'react'
import { useIntl } from 'react-intl'

import {
  useLendingHoldingSearchMutation,
  usePrintLendingReceiptMutation,
  useReturnLendingImmediateMutation,
} from '../../api-helpers/lending/hooks'
import { useToasts } from '../../toasts/useToasts'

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

const isOnLoan = ({ lending }: HoldingLendingBag) =>
  lending !== undefined && lending.returnDate === undefined

const isHoldingId = (value: string) => /^\d+$/.test(value)

type PendingQuery = {
  query: string
  /** Typed or submitted while another operation was running. */
  waited: boolean
}

/** Long enough to read after a run of scans; the default is five seconds. */
const MISSED_OUTCOME_TOAST_MS = 30_000

const useCirculationReturn = () => {
  const { formatMessage } = useIntl()
  const { addToast } = useToasts()
  const searchInputRef = useRef<HTMLInputElement>(null)

  const [query, setQueryState] = useState('')
  // Codes submitted while an operation is running wait here for their turn.
  const [pendingQueries, setPendingQueries] = useState<PendingQuery[]>([])
  const [runningQuery, setRunningQuery] = useState<string | null>(null)
  // The submitted query still shown in the field, or null once staff edit it.
  const submittedQueryRef = useRef<string | null>(null)
  const typedWhileBusyRef = useRef(false)
  const announcedOutcomeRef = useRef<unknown>(null)
  const [results, setResults] = useState<HoldingLendingBag[] | null>(null)
  const [resultsQuery, setResultsQuery] = useState('')
  const [slip, setSlip] = useState<ReturnSlipItem[]>([])

  const searchMutation = useLendingHoldingSearchMutation()
  const returnMutation = useReturnLendingImmediateMutation()
  const printReceiptMutation = usePrintLendingReceiptMutation()

  const focusSearch = useCallback(() => {
    searchInputRef.current?.focus()
    // Selecting a code still being typed would make its next character erase it.
    if (submittedQueryRef.current !== null) {
      searchInputRef.current?.select()
    }
  }, [])

  const setQuery = (value: string) => {
    submittedQueryRef.current = null
    typedWhileBusyRef.current ||= isBusy
    setQueryState(value)
  }

  const clearSubmittedQuery = (submitted: string) => {
    if (submittedQueryRef.current === submitted) {
      submittedQueryRef.current = null
      setQueryState('')
    }
  }

  useEffect(() => {
    focusSearch()
  }, [focusSearch])

  const {
    isBusy: isLastReturnBusy,
    setLastReturn,
    showServerMessage,
    lastReturn,
    ...lastReturnState
  } = useLastReturn({
    onUndone: ({ lending }) => {
      setSlip((prev) => prev.filter((item) => item.lendingId !== lending?.id))
      focusSearch()
    },
    onFineChanged: () => focusSearch(),
  })

  const onSearch = (searchQuery = query) => {
    const trimmed = searchQuery.trim()
    if (!trimmed) {
      return
    }

    submittedQueryRef.current = trimmed
    const waited = isBusy || typedWhileBusyRef.current
    typedWhileBusyRef.current = false
    // The next scan replaces the submitted code instead of appending to it.
    searchInputRef.current?.select()

    if (
      trimmed !== runningQuery &&
      !pendingQueries.some((pending) => pending.query === trimmed)
    ) {
      setPendingQueries((prev) => [...prev, { query: trimmed, waited }])
    }
  }

  const searchAndReturn = async (trimmed: string) => {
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
        trimmed,
      )
      focusSearch()
      return
    }

    const data = response.search.data
    setResults(data)
    setResultsQuery(trimmed)

    const uniqueBag = findUniqueHoldingIdentifierMatch(trimmed, data)
    if (uniqueBag?.lending && isOnLoan(uniqueBag)) {
      await returnLending(uniqueBag.lending.id, trimmed)
    } else {
      focusSearch()
    }
  }

  const runQuery = async (submitted: string) => {
    try {
      await searchAndReturn(submitted)
    } catch {
      // The request itself failed (e.g. no network). Say which code it was,
      // since the next one in line starts right away.
      showServerMessage(
        false,
        undefined,
        undefined,
        formatMessage({
          defaultMessage: 'Falha na devolução',
          id: 'circulation.return.error.return_failed',
        }),
        submitted,
      )
      focusSearch()
    } finally {
      setRunningQuery(null)
    }
  }

  const onPayFine = (fineId: number, exempt?: boolean) => {
    // As in onReturn: the clicked button is about to be disabled.
    focusSearch()

    return lastReturnState.onPayFine(fineId, exempt)
  }

  const onReturn = (lendingId: number) => {
    const shownQuery = query.trim()
    submittedQueryRef.current = shownQuery
    // The clicked button is about to be disabled, which would drop the focus.
    focusSearch()

    const accessionNumber = results?.find(
      (bag) => bag.lending?.id === lendingId,
    )?.holding.accession_number

    return returnLending(lendingId, shownQuery, accessionNumber)
  }

  const returnLending = async (
    lendingId: number,
    submitted: string,
    failureLabel = submitted,
  ) => {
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
        failureLabel,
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

    clearSubmittedQuery(submitted)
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
    runningQuery !== null ||
    isLastReturnBusy ||
    searchMutation.isPending ||
    returnMutation.isPending ||
    printReceiptMutation.isPending

  /**
   * A waiting code replaces the previous outcome before staff can read it, so
   * whatever still needs their attention is repeated in a toast.
   */
  const announceMissedOutcome = () => {
    const outcome = results ?? lastReturn
    if (outcome === announcedOutcomeRef.current) {
      return
    }
    announcedOutcomeRef.current = outcome

    const warn = (title: string, text: string) =>
      addToast({
        id: `circulation-return-missed-${title}-${Date.now()}`,
        title,
        text,
        color: 'warning',
        iconType: 'warning',
        toastLifeTimeMs: MISSED_OUTCOME_TOAST_MS,
      })

    if (results !== null) {
      const match = findUniqueHoldingIdentifierMatch(resultsQuery, results)
      if (results.length > 0 && !match) {
        warn(
          formatMessage({
            defaultMessage: 'Nenhum exemplar devolvido: busque novamente',
            id: 'circulation.return.warning.not_identified',
          }),
          resultsQuery,
        )
      } else if (match && !isOnLoan(match)) {
        warn(
          formatMessage({
            defaultMessage: 'Exemplar não está emprestado',
            id: 'circulation.return.not_on_loan',
          }),
          resultsQuery,
        )
      }
      return
    }

    if (!lastReturn) {
      return
    }

    const { holdingLendingBag, nextReservation } = lastReturn
    const { accession_number: accessionNumber } = holdingLendingBag.holding
    const fine = holdingLendingBag.lendingFine
    if (fine && !fine.payment) {
      warn(
        formatMessage({
          defaultMessage: 'Multa gerada automaticamente',
          id: 'circulation.return.fine.auto_created',
        }),
        accessionNumber,
      )
    }
    if (nextReservation) {
      warn(
        formatMessage({
          defaultMessage: 'Título reservado',
          id: 'circulation.return.reservation.title',
        }),
        accessionNumber,
      )
    }
  }

  // Runs after every render on purpose: the guard is what starts the next code.
  useEffect(() => {
    if (isBusy || pendingQueries.length === 0) {
      return
    }

    const [next, ...rest] = pendingQueries
    setPendingQueries(rest)
    setRunningQuery(next.query)
    if (next.waited) {
      announceMissedOutcome()
    }
    void runQuery(next.query)
  })

  return {
    query,
    setQuery,
    results,
    slip,
    lastReturn,
    ...lastReturnState,
    onPayFine,
    searchInputRef,
    isBusy,
    onSearch,
    onReturn,
    onPrintSlip,
    onClearSlip,
  }
}

export default useCirculationReturn
