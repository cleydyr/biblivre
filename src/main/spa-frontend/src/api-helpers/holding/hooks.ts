import { useMutation, useQuery } from '@tanstack/react-query'

import {
  catalogingQueryKeys,
  unwrap,
  useInvalidateCatalogingQueries,
} from '../cataloging/hooks'

import {
  convertHolding,
  createAutomaticHoldings,
  deleteHolding,
  listHoldings,
  saveHolding,
} from '.'

import type { AutomaticHoldingPayload, HoldingPayload } from './types'

// Under the cataloging keys, so any cataloging write refreshes the list too.
export const holdingQueryKeys = {
  list: (recordId: number) =>
    [...catalogingQueryKeys.all, 'holdings', recordId] as const,
}

export function useHoldings(recordId: number) {
  return useQuery({
    queryKey: holdingQueryKeys.list(recordId),
    queryFn: async () => unwrap(await listHoldings(recordId)).list.data ?? [],
  })
}

export function useConvertHoldingMutation() {
  return useMutation({
    mutationFn: async (payload: HoldingPayload) =>
      unwrap(await convertHolding(payload)).data,
  })
}

// Holding writes change the record's holding counts shown in search results
// and the opened record, so they invalidate those along with the list.

export function useSaveHoldingMutation() {
  const invalidate = useInvalidateCatalogingQueries()

  return useMutation({
    mutationFn: async (payload: HoldingPayload) =>
      unwrap(await saveHolding(payload)),
    onSuccess: invalidate,
  })
}

export function useDeleteHoldingMutation() {
  const invalidate = useInvalidateCatalogingQueries()

  return useMutation({
    mutationFn: async (id: number) => unwrap(await deleteHolding(id)),
    onSuccess: invalidate,
  })
}

export function useCreateAutomaticHoldingsMutation() {
  const invalidate = useInvalidateCatalogingQueries()

  return useMutation({
    mutationFn: async (payload: AutomaticHoldingPayload) =>
      unwrap(await createAutomaticHoldings(payload)).list.data ?? [],
    onSuccess: invalidate,
  })
}
