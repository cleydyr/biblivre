import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as searchApi from '../api-helpers/search'

import { searchQueryKeys, usePaginatedSearch } from './hooks'

import type { ReactNode } from 'react'

import type { SearchResponse } from '../api-helpers/search/types'

vi.mock('../api-helpers/search', () => ({
  getCatalographicSearchResults: vi.fn(),
  paginateCatalographicSearchResults: vi.fn(),
}))

const search = vi.mocked(searchApi)

function searchResponse(id: number, title: string): SearchResponse {
  return {
    success: true,
    search: {
      id,
      record_count: 1,
      record_limit: 1000,
      records_per_page: 25,
      page: 1,
      page_count: 1,
      time: 0,
      data: [{ id: 42, title }],
    },
    indexing_group_count: [],
    record_type: 'biblio',
  } as unknown as SearchResponse
}

describe('usePaginatedSearch', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('runs the search again when search queries are invalidated', async () => {
    search.getCatalographicSearchResults
      .mockResolvedValueOnce(searchResponse(1, 'Antes'))
      .mockResolvedValueOnce(searchResponse(2, 'Depois'))

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    })
    const wrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    )

    const { result } = renderHook(
      () =>
        usePaginatedSearch(
          undefined,
          0,
          'all',
          undefined,
          'simple',
          { enabled: true },
          'work',
        ),
      { wrapper },
    )

    await waitFor(() => expect(result.current.isSuccess).toBe(true))

    await act(() =>
      queryClient.invalidateQueries({ queryKey: searchQueryKeys.all }),
    )

    await waitFor(() =>
      expect(result.current.data).toEqual(searchResponse(2, 'Depois')),
    )
    expect(search.getCatalographicSearchResults).toHaveBeenCalledTimes(2)
  })
})
