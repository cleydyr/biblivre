import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { searchQueryKeys } from '../../search/hooks'
import { LegacyRejectionError } from '..'

import {
  convertBibliographicRecord,
  countBibliographicRecords,
  deleteBibliographicRecord,
  moveBibliographicRecords,
  saveBibliographicRecord,
} from '.'

import type { NonSuccessfulResponse, SuccessfulResponse } from '../types'

import type { RecordDatabase, RecordPayload } from './types'

export const catalogingQueryKeys = {
  all: ['cataloging', 'bibliographic'] as const,
  itemCount: (database: RecordDatabase) =>
    [...catalogingQueryKeys.all, 'item-count', database] as const,
}

/** Turns the legacy `success: false` answer into a rejected promise. */
export function unwrap<T extends SuccessfulResponse>(
  response: T | NonSuccessfulResponse,
): T {
  if (!response.success) {
    throw new LegacyRejectionError(response.message)
  }

  return response
}

/**
 * Any write can change search results, opened records and database counts,
 * so it invalidates all of them.
 */
export function useInvalidateCatalogingQueries() {
  const queryClient = useQueryClient()

  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: searchQueryKeys.all }),
      queryClient.invalidateQueries({ queryKey: catalogingQueryKeys.all }),
    ])
}

export function useBibliographicItemCount(database: RecordDatabase) {
  return useQuery({
    queryKey: catalogingQueryKeys.itemCount(database),
    queryFn: async () =>
      unwrap(await countBibliographicRecords(database)).count,
  })
}

export function useConvertBibliographicRecordMutation() {
  return useMutation({
    mutationFn: async (payload: RecordPayload) =>
      unwrap(await convertBibliographicRecord(payload)).data,
  })
}

export function useSaveBibliographicRecordMutation() {
  const invalidate = useInvalidateCatalogingQueries()

  return useMutation({
    mutationFn: async (payload: RecordPayload) =>
      unwrap(await saveBibliographicRecord(payload)),
    onSuccess: invalidate,
  })
}

export function useDeleteBibliographicRecordMutation() {
  const invalidate = useInvalidateCatalogingQueries()

  return useMutation({
    mutationFn: async ({
      id,
      database,
    }: {
      id: number
      database: RecordDatabase
    }) => unwrap(await deleteBibliographicRecord(id, database)),
    onSuccess: invalidate,
  })
}

export function useMoveBibliographicRecordsMutation() {
  const invalidate = useInvalidateCatalogingQueries()

  return useMutation({
    mutationFn: async ({
      ids,
      database,
    }: {
      ids: number[]
      database: RecordDatabase
    }) => unwrap(await moveBibliographicRecords(ids, database)),
    onSuccess: invalidate,
  })
}
