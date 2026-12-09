import {
  EuiButtonGroup,
  EuiFormRow,
  EuiNotificationBadge,
  EuiSelect,
  useIsWithinBreakpoints,
} from '@elastic/eui'
import { Fragment } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { RECORD_DATABASES } from '../api-helpers/cataloging/constants'
import { useBibliographicItemCount } from '../api-helpers/cataloging/hooks'

import { DATABASE_LABELS, DATABASE_MESSAGES } from './databases'

import type { FC } from 'react'

import type { RecordDatabase } from '../api-helpers/cataloging/types'

type Props = {
  value: RecordDatabase
  onChange: (database: RecordDatabase) => void
}

const DatabaseSelector: FC<Props> = ({ value, onChange }) => {
  const { formatMessage } = useIntl()
  // Four labels with counts do not fit a phone; a select keeps them whole.
  const isNarrow = useIsWithinBreakpoints(['xs', 's'])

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
      {isNarrow ? (
        <DatabaseSelect value={value} onChange={onChange} />
      ) : (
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
      )}
    </EuiFormRow>
  )
}

const DatabaseSelect: FC<Props> = ({ value, onChange }) => {
  const { formatMessage } = useIntl()
  // Fixed list, so the hooks run in the same order on every render.
  const counts = {
    main: useBibliographicItemCount('main').data,
    work: useBibliographicItemCount('work').data,
    private: useBibliographicItemCount('private').data,
    trash: useBibliographicItemCount('trash').data,
  }

  return (
    <EuiSelect
      fullWidth
      aria-label={formatMessage({
        defaultMessage: 'Base de dados',
        id: 'cataloging.database.title',
      })}
      options={RECORD_DATABASES.map((database) => {
        const label = formatMessage(DATABASE_MESSAGES[database])
        const count = counts[database]

        return {
          value: database,
          text: count === undefined ? label : `${label} (${count})`,
        }
      })}
      value={value}
      onChange={(event) => onChange(event.target.value as RecordDatabase)}
    />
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
