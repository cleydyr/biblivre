import type { BibliographicMaterial } from '../search/types'

/**
 * Staff manage any reader's reservations; `self` covers only the reader who is
 * signed in. The backend has separate actions, with separate permissions.
 */
export type ReservationScope = 'staff' | 'self'

export type ReservationReaderSearchPayload = {
  query: string
  /** User field key; blank searches the name or the enrollment */
  field?: string
  /** 1-based page; the backend defaults to the first page */
  page?: number
}

export type ReservationRecordSearchPayload = {
  query: string
  materialType: BibliographicMaterial
  reservedOnly: boolean
}

export type ReservationRecordPagePayload = {
  searchId: number
  /** 1-based page */
  page: number
  /** Indexing group to sort by; blank uses the default one */
  sort?: number
  /** Indexing group the terms were found in; 0 means any */
  indexingGroup: number
}
