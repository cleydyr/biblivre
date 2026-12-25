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
  // Same as `view`, for a refresh that was asked for in an earlier render.
  const latestView = useRef<View | null>(null)
  const latestRequest = useRef(0)
  const pendingLoad = useRef<Promise<void> | null>(null)

  const updateView = (nextView: View | null) => {
    latestView.current = nextView
    setView(nextView)
  }

  /** Remembers what is loading, so that a refresh can wait for it. */
  const track = async (loading: Promise<void>) => {
    pendingLoad.current = loading
    await loading

    if (pendingLoad.current === loading) {
      pendingLoad.current = null
    }
  }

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

  const runSearch = async (payload: ReservationRecordSearchPayload) => {
    const next = await load(() => searchMutation.mutateAsync(payload))

    if (next) {
      updateView(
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

  const runChangeView = async (change: Partial<Omit<View, 'searchId'>>) => {
    if (!latestView.current) {
      return
    }

    const nextView = { ...latestView.current, ...change }
    updateView(nextView)
    await load(() => pageMutation.mutateAsync(nextView))
  }

  const search = (payload: ReservationRecordSearchPayload) =>
    track(runSearch(payload))

  const changeView = (change: Partial<Omit<View, 'searchId'>>) =>
    track(runChangeView(change))

  /**
   * Reloads the current page, whose reservations may have changed. Waits for
   * a search in progress instead of taking its place.
   */
  const refresh = async () => {
    while (pendingLoad.current) {
      await pendingLoad.current
    }

    await changeView({})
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
    refresh,
  }
}

export type RecordSearchState = ReturnType<typeof useRecordSearch>

export default useRecordSearch
