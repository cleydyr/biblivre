export type LendingHoldingSearchPayload = {
  query: string
  holding_list_lendings?: boolean
  /** 1-based page; the backend defaults to the first page */
  page?: number
}

export type LendingUserSearchPayload = {
  query: string
  /** User field key to search in; empty searches by name or enrollment */
  field?: string
  /** 1-based page; the backend defaults to the first page */
  page?: number
}
