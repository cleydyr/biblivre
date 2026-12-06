import { FormattedMessage } from 'react-intl'

import type { ReactNode } from 'react'

import type { RecordDatabase } from '../api-helpers/cataloging/types'

export const DATABASE_LABELS: Record<RecordDatabase, ReactNode> = {
  main: (
    <FormattedMessage
      defaultMessage='Principal'
      id='cataloging.database.main'
    />
  ),
  work: (
    <FormattedMessage defaultMessage='Trabalho' id='cataloging.database.work' />
  ),
  private: (
    <FormattedMessage
      defaultMessage='Privada'
      id='cataloging.database.private'
    />
  ),
  trash: (
    <FormattedMessage defaultMessage='Lixeira' id='cataloging.database.trash' />
  ),
}
