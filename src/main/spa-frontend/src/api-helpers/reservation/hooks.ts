import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useCallback } from 'react'

import { circulationQueryKeys } from '../circulation/hooks'
import { useAuthSession } from '../login/hooks'
import { getStoredSchema } from '../schema/storage'
import { LegacyRejectionError } from '..'

import {
  deleteReservation,
  openOwnReservations,
  paginateRecordsForReservation,
  reserveRecordForReader,
  reserveRecordForSelf,
  searchReadersForReservation,
  searchRecordsForReservation,
} from '.'

import type { ReservationReader } from './response-types'
import type {
  ReservationReaderSearchPayload,
  ReservationRecordPagePayload,
  ReservationRecordSearchPayload,
  ReservationScope,
} from './types'

// User names and reader ids repeat across libraries, so both keys carry the
// library their data came from.
export const reservationQueryKeys = {
  all: ['reservation'] as const,
  self: (username: string | undefined) =>
    [...reservationQueryKeys.all, 'self', getStoredSchema(), username] as const,
  reader: (userId: number | undefined) =>
    [...reservationQueryKeys.all, 'reader', getStoredSchema(), userId] as const,
}

/** The signed-in reader; `null` when the login has no reader record. */
export const useOwnReservations = () => {
  const { data: session, isError: isSessionError } = useAuthSession()
  const username = session?.logged ? session.username : undefined

  // Keyed by user, so the next one to sign in never sees the cached
  // reservations of the previous one.
  const { data, isPending } = useQuery({
    queryKey: reservationQueryKeys.self(username),
    queryFn: async (): Promise<ReservationReader | null> => {
      const response = await openOwnReservations()

      if (response.success) {
        return response.data
      }

      if (response.has_reader === false) {
        return null
      }

      throw new LegacyRejectionError(response.message)
    },
    enabled: username !== undefined,
  })

  return { data, isPending: isPending && !isSessionError }
}

/** Keeps the reader staff picked from the search results up to date. */
export const useReaderReservations = (selected: ReservationReader | null) => {
  const userId = selected?.user.id

  return useQuery({
    queryKey: reservationQueryKeys.reader(userId),
    queryFn: async () => {
      const response = await searchReadersForReservation({
        query: String(userId),
      })

      if (!response.success) {
        throw new LegacyRejectionError(response.message)
      }

      return response.search.data[0]
    },
    enabled: selected !== null,
    initialData: selected ?? undefined,
  })
}

/** Reloads every list of reservations, after one is created or cancelled. */
export const useRefreshReservations = () => {
  const queryClient = useQueryClient()

  return useCallback(
    () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: reservationQueryKeys.all }),
        queryClient.invalidateQueries({ queryKey: circulationQueryKeys.all }),
      ]),
    [queryClient],
  )
}

export const useReservationReaderSearchMutation = () => {
  return useMutation({
    mutationFn: (payload: ReservationReaderSearchPayload) =>
      searchReadersForReservation(payload),
  })
}

export const useReservationRecordSearchMutation = (scope: ReservationScope) => {
  return useMutation({
    mutationFn: (payload: ReservationRecordSearchPayload) =>
      searchRecordsForReservation(scope, payload),
  })
}

export const useReservationRecordPageMutation = (scope: ReservationScope) => {
  return useMutation({
    mutationFn: (payload: ReservationRecordPagePayload) =>
      paginateRecordsForReservation(scope, payload),
  })
}

/** `userId` is required for staff; readers always reserve for themselves. */
export const useReserveMutation = () => {
  return useMutation({
    mutationFn: ({
      recordId,
      userId,
    }: {
      recordId: number
      userId?: number
    }) =>
      userId === undefined
        ? reserveRecordForSelf(recordId)
        : reserveRecordForReader({ recordId, userId }),
  })
}

export const useDeleteReservationMutation = (scope: ReservationScope) => {
  return useMutation({
    mutationFn: (reservationId: number) =>
      deleteReservation(scope, reservationId),
  })
}
