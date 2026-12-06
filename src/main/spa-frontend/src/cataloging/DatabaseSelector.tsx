import { EuiButtonGroup, EuiFormRow, EuiNotificationBadge } from '@elastic/eui'
import { Fragment } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { RECORD_DATABASES } from '../api-helpers/cataloging/constants'
import { useBibliographicItemCount } from '../api-helpers/cataloging/hooks'

import { DATABASE_LABELS } from './databases'

import type { FC } from 'react'

import type { RecordDatabase } from '../api-helpers/cataloging/types'

type Props = {
  value: RecordDatabase
  onChange: (database: RecordDatabase) => void
}

const DatabaseSelector: FC<Props> = ({ value, onChange }) => {
  const { formatMessage } = useIntl()

  return (
    <EuiFormRow
      // The default 400px row is too narrow for four labels with counts and
      // truncates them; the button group itself keeps its natural width.
      fullWidth
      label={
        <FormattedMessage
          defaultMessage='Base de dados'
          id='cataloging.database.title'
        />
      }
    >
      <EuiButtonGroup
        buttonSize='compressed'
        idSelected={value}
        legend={formatMessage({
          defaultMessage: 'Base de dados',
          id: 'cataloging.database.title',
        })}
        options={RECORD_DATABASES.map((database) => ({
          id: database,
          label: <DatabaseOptionLabel database={database} />,
        }))}
        onChange={(id) => onChange(id as RecordDatabase)}
      />
    </EuiFormRow>
  )
}

const DatabaseOptionLabel: FC<{ database: RecordDatabase }> = ({
  database,
}) => {
  // The count is a hint; without it (e.g. no access to the private
  // database) the option still works.
  const { data: count } = useBibliographicItemCount(database)

  return (
    <Fragment>
      {DATABASE_LABELS[database]}
      {count !== undefined && (
        <Fragment>
          {' '}
          <EuiNotificationBadge color='subdued'>{count}</EuiNotificationBadge>
        </Fragment>
      )}
    </Fragment>
  )
}

export default DatabaseSelector
