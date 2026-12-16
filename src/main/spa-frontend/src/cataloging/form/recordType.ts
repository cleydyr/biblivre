import { createContext } from 'react'

import type { MarcRecordType } from '../../legacy_translations/lib'

/**
 * Kind of record the form edits. The form components are shared by
 * bibliographic records and holdings; this picks the labels their fields get
 * without threading a prop through every memoized field.
 */
export const MarcRecordTypeContext =
  createContext<MarcRecordType>('bibliographic')
