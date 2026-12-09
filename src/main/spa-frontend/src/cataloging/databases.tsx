import { defineMessages, FormattedMessage } from 'react-intl'

import type { ReactNode } from 'react'

import type { RecordDatabase } from '../api-helpers/cataloging/types'

export const DATABASE_MESSAGES = defineMessages<RecordDatabase>({
  main: { defaultMessage: 'Principal', id: 'cataloging.database.main' },
  work: { defaultMessage: 'Trabalho', id: 'cataloging.database.work' },
  private: { defaultMessage: 'Privada', id: 'cataloging.database.private' },
  trash: { defaultMessage: 'Lixeira', id: 'cataloging.database.trash' },
})

export const DATABASE_LABELS: Record<RecordDatabase, ReactNode> = {
  main: <FormattedMessage {...DATABASE_MESSAGES.main} />,
  work: <FormattedMessage {...DATABASE_MESSAGES.work} />,
  private: <FormattedMessage {...DATABASE_MESSAGES.private} />,
  trash: <FormattedMessage {...DATABASE_MESSAGES.trash} />,
}
