import { keepPreviousData, useMutation, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'

import { downloadFile } from '../api-helpers/lib'
import {
  downloadExport,
  exportBibliographicRecords,
  getCatalographicSearchResults,
  openBibliographicRecord,
  paginateCatalographicSearchResults,
} from '../api-helpers/search'

import type { UseMutationOptions, UseQueryOptions } from '@tanstack/react-query'

import type { RecordDatabase } from '../api-helpers/cataloging/types'
import type { OpenResponse } from '../api-helpers/search/response-types'
import type {
  BibliographicMaterial,
  EncodedQueryField,
  SearchMode,
  SearchQueryTerms,
  SearchResponse,
} from '../api-helpers/search/types'

// Query keys for cache management
export const searchQueryKeys = {
  all: ['search'] as const,
  results: (
    materiaType: BibliographicMaterial,
    terms?: SearchQueryTerms,
    searchMode?: SearchMode,
    database: RecordDatabase = 'main',
  ) =>
    [
      ...searchQueryKeys.all,
      'results',
      materiaType,
      terms,
      searchMode,
      database,
    ] as const,
  pagination: (searchId?: string, page?: number, sort?: EncodedQueryField) =>
    [...searchQueryKeys.all, 'pagination', searchId, page, sort] as const,
  record: (recordId: number) =>
    [...searchQueryKeys.all, 'record', recordId] as const,
}

export function usePaginatedSearch(
  terms: SearchQueryTerms | undefined,
  page: number,
  materialType: BibliographicMaterial,
  sort?: EncodedQueryField,
  searchMode: SearchMode = 'simple',
  options?: Omit<
    UseQueryOptions<SearchResponse>,
    'queryKey' | 'queryFn' | 'placeholderData'
  >,
  database: RecordDatabase = 'main',
) {
  const [searchId, setSearchId] = useState<string | undefined>(undefined)

  useEffect(() => {
    setSearchId(undefined)
  }, [terms, materialType, searchMode, database])

  const initialQuery = useQuery({
    ...options,
    queryKey: searchQueryKeys.results(
      materialType,
      terms,
      searchMode,
      database,
    ),
    queryFn: () =>
      getCatalographicSearchResults(materialType, terms, searchMode, database),
    // Stays enabled once the search has an id, so that invalidating it after
    // a record is saved, deleted or moved runs the search again; the first
    // page is served from this query. Each run creates a new server-side
    // search, hence the staleTime against refetching on window focus.
    enabled: options?.enabled,
    placeholderData: keepPreviousData,
    staleTime: 60 * 1000,
  })

  useEffect(() => {
    if (
      initialQuery.isSuccess &&
      initialQuery.data.success &&
      initialQuery.data.search.page_count > 0
    ) {
      setSearchId(String(initialQuery.data.search.id))
    }
  }, [initialQuery.isSuccess, initialQuery.data])

  const paginatedSearchQuery = useQuery({
    ...options,
    queryKey: searchQueryKeys.pagination(searchId, page, sort),
    queryFn: () =>
      paginateCatalographicSearchResults(searchId ?? '', page, sort),
    enabled: options?.enabled && searchId !== undefined && page > 0,
    placeholderData: keepPreviousData,
    staleTime: 60 * 1000,
  })

  return page > 0 ? paginatedSearchQuery : initialQuery
}

// Hook for opening a bibliographic record
export function useOpenBibliographicRecord(
  recordId: number,
  options?: Omit<
    UseQueryOptions<OpenResponse>,
    'queryKey' | 'queryFn' | 'staleTime'
  >,
) {
  return useQuery({
    ...options,
    queryKey: searchQueryKeys.record(recordId),
    queryFn: () => openBibliographicRecord(String(recordId)),
    staleTime: 60 * 1000,
  })
}

export function useExportAndDownloadMutation(
  options?: Omit<UseMutationOptions<void, Error, number[]>, 'mutationFn'>,
) {
  return useMutation({
    ...options,
    mutationFn: async (recordIds: number[]) => {
      const exportResponse = await exportBibliographicRecords(recordIds)

      if (!exportResponse.success) {
        throw new Error(exportResponse.message)
      }

      const downloadExportResponse = await downloadExport(exportResponse.uuid)

      downloadFile(downloadExportResponse)
    },
  })
}
