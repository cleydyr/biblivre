import { useRef, useState } from 'react'

import {
  useReservationRecordPageMutation,
  useReservationRecordSearchMutation,
} from '../../api-helpers/reservation/hooks'

import type {
  ReservationRecordSearchResponse,
  SuccessfulReservationRecordSearchResponse,
} from '../../api-helpers/reservation/response-types'
import type {
  ReservationRecordSearchPayload,
  ReservationScope,
} from '../../api-helpers/reservation/types'

type View = {
  searchId: number
  /** 1-based */
  page: number
  sort?: number
  indexingGroup: number
}

export type RecordSearchResult =
  | { status: 'idle' }
  | { status: 'failed' }
  | { status: 'empty'; message?: string }
  | { status: 'found'; response: SuccessfulReservationRecordSearchResponse }

const toResult = (
  response: ReservationRecordSearchResponse,
): RecordSearchResult =>
  response.success
    ? { status: 'found', response }
    : { status: 'empty', message: response.message }

/** Record search of the reservation pages: one server-side search, paged. */
const useRecordSearch = (scope: ReservationScope) => {
  const searchMutation = useReservationRecordSearchMutation(scope)
  const pageMutation = useReservationRecordPageMutation(scope)
  const [result, setResult] = useState<RecordSearchResult>({ status: 'idle' })
  const [view, setView] = useState<View | null>(null)
  const latestRequest = useRef(0)

  /** Runs a request and keeps its answer, unless a newer one was started. */
  const load = async (
    request: () => Promise<ReservationRecordSearchResponse>,
  ): Promise<RecordSearchResult | null> => {
    latestRequest.current += 1
    const requestNumber = latestRequest.current
    const next = await request()
      .then(toResult)
      .catch((): RecordSearchResult => ({ status: 'failed' }))

    if (requestNumber !== latestRequest.current) {
      return null
    }

    setResult(next)

    return next
  }

  const search = async (payload: ReservationRecordSearchPayload) => {
    const next = await load(() => searchMutation.mutateAsync(payload))

    if (next) {
      setView(
        next.status === 'found'
          ? {
              searchId: next.response.search.id,
              page: next.response.search.page,
              indexingGroup: 0,
            }
          : null,
      )
    }
  }

  const changeView = async (change: Partial<Omit<View, 'searchId'>>) => {
    if (!view) {
      return
    }

    const nextView = { ...view, ...change }
    setView(nextView)
    await load(() => pageMutation.mutateAsync(nextView))
  }

  return {
    result,
    view,
    isLoading: searchMutation.isPending || pageMutation.isPending,
    search,
    goToPage: (page: number) => changeView({ page }),
    sortBy: (sort: number) => changeView({ sort, page: 1 }),
    filterByGroup: (indexingGroup: number) =>
      changeView({ indexingGroup, page: 1 }),
    /** Reloads the current page, whose reservations may have changed. */
    refresh: () => changeView({}),
  }
}

export type RecordSearchState = ReturnType<typeof useRecordSearch>

export default useRecordSearch
