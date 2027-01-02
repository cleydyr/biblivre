import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useRef, useState } from 'react'
import { useIntl } from 'react-intl'

import {
  circulationQueryKeys,
  useCirculationUserTabData,
} from '../../api-helpers/circulation/hooks'
import {
  useLendHoldingMutation,
  useLendingHoldingSearchMutation,
  useLendingReaderSearchMutation,
  usePrintLendingReceiptMutation,
  useRenewLendingMutation,
  useReturnLendingImmediateMutation,
} from '../../api-helpers/lending/hooks'
import { useUserType } from '../../api-helpers/user-type/hooks'
import { useToasts } from '../../toasts/useToasts'
import { findUniqueHoldingIdentifierMatch } from '../return/useCirculationReturn'
import useLastReturn from '../return/useLastReturn'

import {
  applyBagToReader,
  applyBagToResults,
  getHoldingStatus,
  getLendBlockReason,
  getNeighbourReader,
  getReceiptLendingIds,
  isReservedForOtherReaders,
  sumPendingFines,
} from './lendingState'

import type { HoldingLendingBag } from '../../api-helpers/circulation/response-types'
import type { LendingReader } from '../../api-helpers/lending/response-types'

import type { SessionOperation } from './lendingState'

export type Paging = {
  /** 1-based */
  page: number
  pageCount: number
  total: number
  pageSize: number
}

type PaginatedSearch = {
  success: boolean
  search?: {
    page: number
    page_count: number
    record_count: number
    records_per_page: number
  }
}

const toPaging = ({ search }: PaginatedSearch): Paging | null =>
  search
    ? {
        page: search.page,
        pageCount: search.page_count,
        total: search.record_count,
        pageSize: search.records_per_page,
      }
    : null

const useCirculationLending = () => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()
  const queryClient = useQueryClient()

  const [readerQuery, setReaderQuery] = useState('')
  const [readerResults, setReaderResults] = useState<LendingReader[] | null>(
    null,
  )
  const [readerPaging, setReaderPaging] = useState<Paging | null>(null)
  const [readerEmptyMessage, setReaderEmptyMessage] = useState<string>()
  const [readerField, setReaderField] = useState('')
  // The field of the results on screen, which may differ from the select.
  const [searchedField, setSearchedField] = useState('')
  const [loadedReaderQuery, setLoadedReaderQuery] = useState('')
  const [reader, setReader] = useState<LendingReader | null>(null)

  const [holdingQuery, setHoldingQuery] = useState('')
  const [holdingNotice, setHoldingNotice] = useState<string>()
  const [onlyLent, setOnlyLent] = useState(false)
  const [holdingResults, setHoldingResults] = useState<
    HoldingLendingBag[] | null
  >(null)
  const [holdingPaging, setHoldingPaging] = useState<Paging | null>(null)
  const [holdingEmptyMessage, setHoldingEmptyMessage] = useState<string>()

  const [currencySymbol, setCurrencySymbol] = useState('')
  const [announcement, setAnnouncement] = useState('')
  const holdingInputRef = useRef<HTMLInputElement | null>(null)
  const readerInputRef = useRef<HTMLInputElement | null>(null)
  // Identifies the reader search whose response is still wanted.
  const readerRequestRef = useRef(0)
  // True from a holding search until the lending it may start has finished. A
  // ref, because a second Enter can arrive before the next render.
  const isHoldingBusyRef = useRef(false)
  // What happened to the holding field since the last search it started:
  // nothing, a new text, or a new text whose search was ignored.
  const holdingInputStateRef = useRef<'submitted' | 'edited' | 'ignored'>(
    'submitted',
  )
  const latestHoldingQueryRef = useRef('')
  const submittedHoldingQueryRef = useRef('')
  const lastReturnTitleRef = useRef<HTMLHeadingElement>(null)

  const [operations, setOperations] = useState<SessionOperation[]>([])

  const readerSearchMutation = useLendingReaderSearchMutation()
  const holdingSearchMutation = useLendingHoldingSearchMutation()
  const lendMutation = useLendHoldingMutation()
  const renewMutation = useRenewLendingMutation()
  const returnMutation = useReturnLendingImmediateMutation()
  const printReceiptMutation = usePrintLendingReceiptMutation()

  const readerId = reader?.user.id
  const { data: userType } = useUserType(reader?.user.type)
  const { data: finesData, isFetching: isFetchingFines } =
    useCirculationUserTabData(readerId ?? 0, 'fines', readerId !== undefined)

  const lendingLimit = userType?.lendingLimit
  const blockReason = reader
    ? getLendBlockReason(reader, lendingLimit)
    : 'no_reader'
  const pendingFines =
    finesData && !isFetchingFines
      ? sumPendingFines(finesData.data.data ?? [])
      : undefined

  const notify = (
    success: boolean,
    message: string | undefined,
    fallback: string,
  ) => {
    showToast({
      id: `circulation-lending-${Date.now()}`,
      title: message || fallback,
      color: success ? 'success' : 'danger',
      iconType: success ? 'check' : 'error',
    })
  }

  const recordOperation = (
    kind: SessionOperation['kind'],
    bag: HoldingLendingBag,
  ) => {
    if (!bag.lending) {
      return
    }

    const { id: lendingId, userId } = bag.lending

    setOperations((previous) => [
      ...previous,
      {
        kind,
        readerId: userId,
        lendingId,
        holdingId: bag.holding.id,
        at: Date.now(),
      },
    ])
  }

  const setHoldingInput = useCallback((node: HTMLInputElement | null) => {
    holdingInputRef.current = node
  }, [])

  const setReaderInput = useCallback((node: HTMLInputElement | null) => {
    readerInputRef.current = node
  }, [])

  // Lending, renewing and returning can remove the button that was pressed, so
  // focus goes to where the desk continues: the next holding to look up.
  const focusHoldingSearch = () => holdingInputRef.current?.focus()

  const invalidateFines = (userId: number | undefined) => {
    if (userId !== undefined) {
      void queryClient.invalidateQueries({
        queryKey: circulationQueryKeys.userTabData(userId, 'fines'),
      })
    }
  }

  const {
    isBusy: isLastReturnBusy,
    lastReturn,
    setLastReturn,
    onPayFine,
    onAdjustFine,
    onUndo,
    undoStillAvailable,
    adjustFineId,
    setAdjustFineId,
    adjustValue,
    setAdjustValue,
  } = useLastReturn({
    onUndone: (bag) => {
      applyBag(bag)
      setOperations((previous) =>
        previous.filter(
          ({ kind, lendingId }) =>
            kind !== 'return' || lendingId !== bag.lending?.id,
        ),
      )
      invalidateFines(bag.lending?.userId)
      focusHoldingSearch()
    },
    onFineChanged: (userId) => {
      invalidateFines(userId)
      lastReturnTitleRef.current?.focus()
    },
  })

  const dismissLastReturn = () => {
    setLastReturn(null)
    focusHoldingSearch()
  }

  const applyBag = (bag: HoldingLendingBag) => {
    setReader((current) => current && applyBagToReader(current, bag))
    // Coming back to a reader from the list must show the same lendings.
    setReaderResults(
      (current) => current?.map((row) => applyBagToReader(row, bag)) ?? null,
    )
    setHoldingResults((current) => applyBagToResults(current, bag))
  }

  const discardReaderRequests = () => {
    readerRequestRef.current += 1
  }

  // Resolves to null when the response came too late to matter: staff cleared
  // the reader or the search, or started another one, in the meantime.
  const requestReaders = async (query: string, field: string, page: number) => {
    discardReaderRequests()
    const request = readerRequestRef.current
    const response = await readerSearchMutation.mutateAsync({
      query,
      field,
      page,
    })

    if (request !== readerRequestRef.current) {
      return null
    }

    if (response.success) {
      setReaderPaging(toPaging(response))
      setSearchedField(field)
      setReaderResults(response.search.data)
      setReaderEmptyMessage(undefined)
      setCurrencySymbol(response.currency_symbol ?? '')
    }

    return response
  }

  // queryOverride lets callers (e.g. a barcode scan) search with a value that
  // was just set but is not yet visible in readerQuery state.
  const searchReaders = async (page = 1, queryOverride?: string) => {
    const query = (queryOverride ?? readerQuery).trim()
    const response = await requestReaders(query, readerField, page)

    if (!response) {
      return
    }

    if (!response.success) {
      setReaderPaging(null)
      setSearchedField(readerField)
      setReaderResults([])
      setReaderEmptyMessage(response.message)
      setAnnouncement(response.message)
      return
    }

    const { search } = response

    setLoadedReaderQuery(query)

    // Like the classic screen, a single match is opened right away.
    if (search.record_count === 1 && search.data.length === 1) {
      selectReader(search.data[0])
      return
    }

    setAnnouncement(
      formatMessage(
        {
          defaultMessage:
            '{count, plural, one {# leitor encontrado} other {# leitores encontrados}}',
          id: 'circulation.lending.page.reader.found',
        },
        { count: search.record_count },
      ),
    )
  }

  const showReader = (selected: LendingReader) => {
    setReader(selected)
    setAnnouncement(
      formatMessage(
        {
          defaultMessage: 'Leitor selecionado: {name}',
          id: 'circulation.lending.page.reader.selected',
        },
        { name: selected.user.name },
      ),
    )
  }

  const selectReader = (selected: LendingReader) => {
    showReader(selected)
    focusHoldingSearch()
  }

  const clearReader = () => {
    discardReaderRequests()
    setReader(null)
  }

  const clearReaderSearch = () => {
    discardReaderRequests()
    setReaderQuery('')
    setReaderResults(null)
    setReaderPaging(null)
    readerInputRef.current?.focus()
  }

  const clearHoldingSearch = () => {
    changeHoldingQuery('')
    setHoldingNotice(undefined)
    setHoldingResults(null)
    setHoldingPaging(null)
    focusHoldingSearch()
  }

  const getNeighbour = (step: 1 | -1) =>
    reader && readerResults
      ? getNeighbourReader(readerResults, reader.user.id, readerPaging, step)
      : null

  const stepReader = async (step: 1 | -1) => {
    const neighbour = getNeighbour(step)

    if (!neighbour) {
      return
    }

    if ('index' in neighbour) {
      const next = readerResults?.[neighbour.index]

      if (next) {
        showReader(next)
      }

      return
    }

    const response = await requestReaders(
      loadedReaderQuery,
      searchedField,
      neighbour.page,
    )

    if (!response) {
      return
    }

    // The current page stays, so the step can be tried again.
    if (!response.success) {
      notify(
        false,
        response.message,
        formatMessage({
          defaultMessage: 'Não foi possível carregar o leitor',
          id: 'circulation.lending.page.toast.reader_step_failed',
        }),
      )
      return
    }

    const next = response.search.data.at(step === 1 ? 0 : -1)

    if (next) {
      showReader(next)
    }
  }

  const changeHoldingQuery = (query: string) => {
    holdingInputStateRef.current = 'edited'
    latestHoldingQueryRef.current = query
    setHoldingQuery(query)
  }

  const selectFocusedHoldingInput = () => {
    const input = holdingInputRef.current

    if (input && input === document.activeElement) {
      input.select()
    }
  }

  // Shown until the next search. Not a toast, which the one with the lending's
  // outcome would replace.
  const reportIgnoredSearch = () => {
    // Scanning again replaces the code; Enter searches it.
    selectFocusedHoldingInput()

    const query = latestHoldingQueryRef.current.trim()

    if (query === '' || query === submittedHoldingQueryRef.current) {
      return
    }

    const notice = formatMessage(
      {
        defaultMessage:
          '"{query}" não foi pesquisado porque havia outra operação em andamento. Pesquise novamente.',
        id: 'circulation.lending.page.holding.search_ignored',
      },
      { query },
    )
    setHoldingNotice(notice)
    setAnnouncement(notice)
  }

  const settleHoldingInput = () => {
    const input = holdingInputRef.current

    if (holdingInputStateRef.current === 'ignored') {
      // The finished operation may have announced its own result meanwhile.
      reportIgnoredSearch()
    } else if (
      holdingInputStateRef.current === 'submitted' &&
      input &&
      input === document.activeElement
    ) {
      // The text was not replaced, so staff can go on refining it.
      input.setSelectionRange(input.value.length, input.value.length)
    }
  }

  // Drops the task, instead of queueing it, while another one is running.
  const runHoldingTask = async (task: () => Promise<void>) => {
    if (isHoldingBusyRef.current) {
      return
    }

    isHoldingBusyRef.current = true

    try {
      await task()
    } finally {
      isHoldingBusyRef.current = false
      settleHoldingInput()
    }
  }

  const lend = async (bag: HoldingLendingBag) => {
    if (!reader) {
      return
    }

    const response = await lendMutation.mutateAsync({
      holdingId: bag.holding.id,
      userId: reader.user.id,
    })

    notify(
      response.success,
      response.message,
      response.success
        ? formatMessage({
            defaultMessage: 'Empréstimo realizado',
            id: 'circulation.lending.page.toast.lent',
          })
        : formatMessage({
            defaultMessage: 'Não foi possível realizar o empréstimo',
            id: 'circulation.lending.page.toast.lend_failed',
          }),
    )

    if (response.success) {
      applyBag(response.data)
      recordOperation('lend', response.data)
      focusHoldingSearch()
    }
  }

  const loadHoldings = async (
    page: number,
    includeLentOnly: boolean,
    query: string,
  ) => {
    const response = await holdingSearchMutation.mutateAsync({
      query,
      holding_list_lendings: includeLentOnly,
      page,
    })

    setHoldingPaging(toPaging(response))

    if (!response.success) {
      setHoldingResults([])
      setHoldingEmptyMessage(response.message)
      setAnnouncement(response.message)
      return
    }

    const results = response.search.data
    setHoldingResults(results)
    setHoldingEmptyMessage(undefined)
    setCurrencySymbol(response.currency_symbol ?? '')
    setAnnouncement(
      formatMessage(
        {
          defaultMessage:
            '{count, plural, one {# exemplar encontrado} other {# exemplares encontrados}}',
          id: 'circulation.lending.page.holding.found',
        },
        { count: response.search.record_count },
      ),
    )

    // A scanned accession number that matches one available holding is lent
    // right away, like the Return screen does for returns. A title reserved
    // for other readers is left on screen so the reservation callout is seen.
    const match =
      page === 1 ? findUniqueHoldingIdentifierMatch(query, results) : null

    if (
      match &&
      reader &&
      blockReason === null &&
      getHoldingStatus(match, reader.user.id) === 'available' &&
      !isReservedForOtherReaders(match, reader)
    ) {
      await lend(match)

      // Staff may already be typing the next code, even one that starts like
      // this one. The same code submitted again is a repeated scan.
      if (
        holdingInputStateRef.current !== 'edited' &&
        latestHoldingQueryRef.current.trim() === query
      ) {
        changeHoldingQuery('')
      }
    }
  }

  const searchHoldings = (
    page = 1,
    includeLentOnly = onlyLent,
    queryOverride?: string,
  ) => {
    if (isHoldingBusyRef.current) {
      if (holdingInputStateRef.current === 'edited') {
        holdingInputStateRef.current = 'ignored'
        reportIgnoredSearch()
      }

      return Promise.resolve()
    }

    return runHoldingTask(() => {
      const query = (queryOverride ?? holdingQuery).trim()

      holdingInputStateRef.current = 'submitted'
      submittedHoldingQueryRef.current = query
      setHoldingNotice(undefined)
      // The next code read replaces this one instead of being appended to it.
      selectFocusedHoldingInput()

      return loadHoldings(page, includeLentOnly, query)
    })
  }

  const changeOnlyLent = (value: boolean) => {
    // The results on their way would not match the new filter.
    if (isHoldingBusyRef.current) {
      return
    }

    setOnlyLent(value)

    if (holdingResults !== null) {
      void searchHoldings(1, value)
    }
  }

  const renew = async (bag: HoldingLendingBag) => {
    if (!bag.lending) {
      return
    }

    const response = await renewMutation.mutateAsync(bag.lending.id)

    notify(
      response.success,
      response.message,
      response.success
        ? formatMessage({
            defaultMessage: 'Empréstimo renovado',
            id: 'circulation.lending.page.toast.renewed',
          })
        : formatMessage({
            defaultMessage: 'Não foi possível renovar o empréstimo',
            id: 'circulation.lending.page.toast.renew_failed',
          }),
    )

    if (response.success) {
      applyBag(response.data)
      recordOperation('renew', response.data)
    }
  }

  const giveBack = async (bag: HoldingLendingBag) => {
    if (!bag.lending) {
      return
    }

    const { userId, daysLate, dailyFine, estimatedFine } = bag.lending
    const response = await returnMutation.mutateAsync(bag.lending.id)

    notify(
      response.success,
      response.message,
      response.success
        ? formatMessage({
            defaultMessage: 'Devolução realizada',
            id: 'circulation.lending.page.toast.returned',
          })
        : formatMessage({
            defaultMessage: 'Não foi possível realizar a devolução',
            id: 'circulation.lending.page.toast.return_failed',
          }),
    )

    if (response.success) {
      applyBag(response.data)
      recordOperation('return', response.data)
      // The server drops the late figures once the lending is closed.
      setLastReturn({
        holdingLendingBag: {
          ...response.data,
          lending: response.data.lending && {
            ...response.data.lending,
            daysLate,
            dailyFine,
            estimatedFine,
          },
        },
        undoAvailableUntil: response.undo_available_until,
        nextReservation: response.next_reservation,
      })
      // A late return creates a fine on the server.
      invalidateFines(userId)
    }
  }

  const receiptLendingIds = readerId
    ? getReceiptLendingIds(operations, readerId)
    : []

  const printReceipt = async () => {
    if (receiptLendingIds.length === 0) {
      return
    }

    const response = await printReceiptMutation.mutateAsync(receiptLendingIds)

    if (!response.success) {
      notify(
        false,
        response.message,
        formatMessage({
          defaultMessage: 'Não foi possível gerar o recibo',
          id: 'circulation.lending.page.toast.receipt_failed',
        }),
      )
      return
    }

    const printWindow = window.open('', '_blank')

    if (!printWindow) {
      notify(
        false,
        undefined,
        formatMessage({
          defaultMessage:
            'O navegador bloqueou a janela do recibo. Permita pop-ups e tente de novo.',
          id: 'circulation.lending.page.toast.receipt_popup_blocked',
        }),
      )
      return
    }

    printWindow.document.write(response.receipt)
    printWindow.document.close()
    printWindow.focus()
    printWindow.print()
  }

  const isMutating =
    isLastReturnBusy ||
    lendMutation.isPending ||
    renewMutation.isPending ||
    returnMutation.isPending ||
    printReceiptMutation.isPending

  return {
    readerSearch: {
      query: readerQuery,
      setQuery: setReaderQuery,
      results: readerResults,
      paging: readerPaging,
      emptyMessage: readerEmptyMessage,
      isLoading: readerSearchMutation.isPending,
      field: readerField,
      setField: setReaderField,
      searchedField,
      inputRef: setReaderInput,
      onSearch: searchReaders,
      onClear: clearReaderSearch,
    },
    readerNavigation: {
      position:
        reader && readerResults
          ? ((readerPaging?.page ?? 1) - 1) * (readerPaging?.pageSize ?? 0) +
            readerResults.findIndex(({ user }) => user.id === reader.user.id) +
            1
          : 0,
      total: readerPaging?.total ?? readerResults?.length ?? 0,
      hasPrevious: getNeighbour(-1) !== null,
      hasNext: getNeighbour(1) !== null,
      isLoading: readerSearchMutation.isPending,
      onPrevious: () => void stepReader(-1),
      onNext: () => void stepReader(1),
    },
    lastReturnPanel: lastReturn && {
      lastReturn,
      undoStillAvailable,
      // Another return in progress is about to replace this panel.
      isBusy: isMutating,
      adjustFineId,
      setAdjustFineId,
      adjustValue,
      setAdjustValue,
      onUndo: () => void onUndo(),
      onPayFine: (fineId: number, exempt?: boolean) =>
        void onPayFine(fineId, exempt),
      onAdjustFine: () => void onAdjustFine(),
      onDismiss: dismissLastReturn,
    },
    lastReturnTitleRef,
    announcement,
    currencySymbol,
    holdingSearch: {
      query: holdingQuery,
      setQuery: changeHoldingQuery,
      notice: holdingNotice,
      onlyLent,
      setOnlyLent: changeOnlyLent,
      results: holdingResults,
      paging: holdingPaging,
      emptyMessage: holdingEmptyMessage,
      isLoading: holdingSearchMutation.isPending || lendMutation.isPending,
      inputRef: setHoldingInput,
      onSearch: searchHoldings,
      onClear: clearHoldingSearch,
    },
    reader,
    userType,
    pendingFines,
    blockReason,
    receiptCount: receiptLendingIds.length,
    isMutating,
    onSelectReader: selectReader,
    onClearReader: clearReader,
    onLend: (bag: HoldingLendingBag) => runHoldingTask(() => lend(bag)),
    onRenew: renew,
    onReturn: giveBack,
    onPrintReceipt: printReceipt,
  }
}

export type CirculationLendingState = ReturnType<typeof useCirculationLending>

export default useCirculationLending
