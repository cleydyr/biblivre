import { useMutation, useQuery } from '@tanstack/react-query'

import { Configuration, ISBNLookupApi } from '../../generated-sources'
import { BIBLIVRE_ENDPOINT } from '../constants'
import { defaultRestApiFetchOptions } from '../rest-api'

function createIsbnLookupApi() {
  return new ISBNLookupApi(
    new Configuration({
      basePath: `${BIBLIVRE_ENDPOINT}/api/v2`,
    }),
  )
}

export const isbnLookupEnabledQueryKey = () => ['isbn-lookup-enabled'] as const

/** Whether a metadata provider is configured, so the lookup can be offered. */
export function useIsbnLookupEnabled() {
  const api = createIsbnLookupApi()

  return useQuery({
    queryKey: isbnLookupEnabledQueryKey(),
    queryFn: async () => {
      const response = await api.getIsbnLookupEnabled(
        defaultRestApiFetchOptions,
      )

      return response.enabled
    },
    // Configuration only changes with a redeploy.
    staleTime: Infinity,
  })
}

export function useLookupBookByIsbnMutation() {
  const api = createIsbnLookupApi()

  return useMutation({
    mutationFn: (isbn: string) =>
      api.lookupBookByIsbn({ isbn }, defaultRestApiFetchOptions),
  })
}
