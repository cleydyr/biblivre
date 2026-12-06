import { EuiCallOut, EuiFieldSearch, EuiFlexGroup } from '@elastic/eui'
import { useDeferredValue, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import DatafieldAccordion from './DatafieldAccordion'
import { matchesFilter } from './labels'

import type { Dispatch, FC } from 'react'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

import type { RecordFormAction, RecordFormValues } from './model'

type Props = {
  fields: CataloguingFormField[]
  values: RecordFormValues
  dispatch: Dispatch<RecordFormAction>
}

const RecordFormEditor: FC<Props> = ({ fields, values, dispatch }) => {
  const { formatMessage } = useIntl()
  const [filter, setFilter] = useState('')
  const deferredFilter = useDeferredValue(filter)

  const visibleFields = fields.filter((field) =>
    matchesFilter(field, deferredFilter),
  )

  return (
    <EuiFlexGroup direction='column' gutterSize='s'>
      <EuiFieldSearch
        fullWidth
        isClearable
        aria-label={formatMessage({
          defaultMessage: 'Filtrar campos do formulário',
          id: 'cataloging.form.filter',
        })}
        placeholder={formatMessage({
          defaultMessage: 'Filtrar campos por nome ou número (ex.: 245)',
          id: 'cataloging.form.filter.placeholder',
        })}
        value={filter}
        onChange={(event) => setFilter(event.target.value)}
      />
      {visibleFields.length === 0 && (
        <EuiCallOut
          announceOnMount
          iconType='magnify'
          size='s'
          title={
            <FormattedMessage
              defaultMessage='Nenhum campo corresponde ao filtro'
              id='cataloging.form.filter.empty'
            />
          }
        />
      )}
      {visibleFields.map((field) => (
        <DatafieldAccordion
          key={field.datafield}
          dispatch={dispatch}
          field={field}
          occurrences={values.datafields[field.datafield] ?? []}
        />
      ))}
    </EuiFlexGroup>
  )
}

export default RecordFormEditor
