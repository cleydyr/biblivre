import { DIGITS } from './constants'

import type { RecordDatabase } from '../cataloging/types'

import type { Digit, MarcField } from './response-types'
import type {
  AdvancedQueryTerm,
  BibliographicMaterial,
  MarcDatafield,
  SearchMode,
  SearchQueryTerms,
  SimpleQueryTerm,
} from './types'

type SimpleSearchTerms = {
  search_terms: [SimpleQueryTerm]
}

type AdvancedSearchTerms = {
  search_terms: AdvancedQueryTerm[]
}

type SearchTerms = SimpleSearchTerms | AdvancedSearchTerms

export function isAdvancedQuery(
  terms: SearchQueryTerms,
): terms is AdvancedQueryTerm[] {
  return Array.isArray(terms)
}

export function getSearchTerms(
  terms: SearchQueryTerms | undefined,
): SearchTerms | undefined {
  if (terms === undefined) {
    return undefined
  }

  if (isAdvancedQuery(terms)) {
    return {
      search_terms: terms,
    }
  }

  return {
    search_terms: [terms],
  }
}

export function getSearchMode(
  query: SearchQueryTerms | undefined,
  explicitMode?: SearchMode,
): SearchMode {
  if (explicitMode === 'intelligent') {
    return 'intelligent'
  }

  if (query === undefined) {
    return 'list_all'
  }

  if (Array.isArray(query)) {
    return 'advanced'
  }

  if (explicitMode === 'simple' || explicitMode === undefined) {
    return 'simple'
  }

  return explicitMode
}

export function isMarcDatafield(value: MarcField): value is MarcDatafield {
  return /^00\d$/.test(value) === false
}

export function isDigit(value: unknown): value is Digit {
  return DIGITS.includes(value as Digit)
}

/** The `search_parameters` JSON of the legacy `search` and Excel export actions. */
export function buildSearchParameters(
  materialType: BibliographicMaterial,
  terms: SearchQueryTerms | undefined,
  searchMode: SearchMode | undefined,
  database: RecordDatabase = 'main',
): string {
  return JSON.stringify({
    database,
    material_type: materialType,
    search_mode: getSearchMode(terms, searchMode),
    ...getSearchTerms(terms),
  })
}
