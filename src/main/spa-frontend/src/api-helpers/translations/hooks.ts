import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { Configuration, TranslationApi } from '../../generated-sources'
import { BIBLIVRE_ENDPOINT } from '../constants'
import { defaultRestApiFetchOptions } from '../rest-api'

import type { LibraryTranslations } from '../../generated-sources'

export const TRANSLATIONS_QUERY_KEY = ['translations'] as const

function fetchTranslations(language?: string): Promise<LibraryTranslations> {
  const api = new TranslationApi(
    new Configuration({ basePath: `${BIBLIVRE_ENDPOINT}/api/v2` }),
  )

  return api.getTranslations({ i18n: language }, defaultRestApiFetchOptions)
}

/** The language of the session and the labels of the current library in it. */
export function useTranslations() {
  const queryClient = useQueryClient()

  return useQuery({
    queryKey: TRANSLATIONS_QUERY_KEY,
    // The server keeps one language per library. Asking for the language on
    // screen keeps it when the user moves to another library.
    queryFn: () =>
      fetchTranslations(
        queryClient.getQueryData<LibraryTranslations>(TRANSLATIONS_QUERY_KEY)
          ?.language,
      ),
    staleTime: Infinity,
    // The app waits for the first answer, and works without it.
    retry: 1,
  })
}

/** Changes the language of the session, for the classic interface as well. */
export function useSwitchLanguage() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (language: string) => fetchTranslations(language),
    onSuccess: async (translations) => {
      await queryClient.cancelQueries({ queryKey: TRANSLATIONS_QUERY_KEY })
      queryClient.setQueryData(TRANSLATIONS_QUERY_KEY, translations)

      // Some answers carry text in the language of the session.
      void queryClient.invalidateQueries({
        predicate: ({ queryKey }) => queryKey[0] !== TRANSLATIONS_QUERY_KEY[0],
      })
    },
  })
}
