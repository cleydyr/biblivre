import {
  EuiAccordion,
  EuiBadge,
  EuiButtonEmpty,
  EuiButtonIcon,
  EuiFlexGroup,
  EuiFlexItem,
  EuiHorizontalRule,
  EuiPanel,
  EuiTextColor,
  EuiTitle,
  EuiToolTip,
} from '@elastic/eui'
import { Fragment, memo, useContext } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useLegacyTranslator } from '../../legacy_translations/context'

import DatafieldOccurrenceEditor from './DatafieldOccurrenceEditor'
import { datafieldLabel } from './labels'
import { hasValues } from './model'
import { MarcRecordTypeContext } from './recordType'

import type { Dispatch, FC } from 'react'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

import type { DatafieldOccurrence, RecordFormAction } from './model'

type Props = {
  field: CataloguingFormField
  occurrences: DatafieldOccurrence[]
  /** Whether the field starts expanded; it always does when it has values. */
  isOpenByDefault: boolean
  dispatch: Dispatch<RecordFormAction>
}

const DatafieldAccordion: FC<Props> = ({
  field,
  occurrences,
  isOpenByDefault,
  dispatch,
}) => {
  const { formatMessage } = useIntl()
  const translator = useLegacyTranslator()
  const tag = field.datafield
  const label = datafieldLabel(
    translator,
    tag,
    useContext(MarcRecordTypeContext),
  )
  const filledCount = occurrences.filter(hasValues).length

  const removeOccurrenceLabel = (index: number) =>
    formatMessage(
      {
        defaultMessage: 'Remover ocorrência {index} de {field}',
        id: 'cataloging.form.datafield.remove',
      },
      { index: index + 1, field: label },
    )

  return (
    <EuiPanel hasBorder paddingSize='s'>
      <EuiAccordion
        buttonContent={
          <EuiTitle size='xxs'>
            <h4>
              {label} <EuiTextColor color='subdued'>({tag})</EuiTextColor>
            </h4>
          </EuiTitle>
        }
        extraAction={
          filledCount > 0 && (
            <EuiBadge color='hollow'>
              <FormattedMessage
                defaultMessage='{count, plural, one {# preenchido} other {# preenchidos}}'
                id='cataloging.form.datafield.filled'
                values={{ count: filledCount }}
              />
            </EuiBadge>
          )
        }
        id={`cataloging-form-datafield-${tag}`}
        initialIsOpen={isOpenByDefault || filledCount > 0}
        paddingSize='s'
      >
        <EuiFlexGroup direction='column' gutterSize='s'>
          {occurrences.map((occurrence, index) => (
            // Occurrences have no identity of their own; position is the key.

            <Fragment key={index}>
              {index > 0 && <EuiHorizontalRule margin='xs' />}
              <EuiFlexGroup gutterSize='s' responsive={false}>
                <EuiFlexItem>
                  <DatafieldOccurrenceEditor
                    dispatch={dispatch}
                    field={field}
                    occurrence={occurrence}
                    occurrenceIndex={index}
                  />
                </EuiFlexItem>
                {field.repeatable && occurrences.length > 1 && (
                  <EuiFlexItem grow={false}>
                    <EuiToolTip
                      disableScreenReaderOutput
                      content={removeOccurrenceLabel(index)}
                    >
                      <EuiButtonIcon
                        aria-label={removeOccurrenceLabel(index)}
                        color='danger'
                        iconType='trash'
                        onClick={() =>
                          dispatch({
                            type: 'removeOccurrence',
                            field,
                            occurrence: index,
                          })
                        }
                      />
                    </EuiToolTip>
                  </EuiFlexItem>
                )}
              </EuiFlexGroup>
            </Fragment>
          ))}
          {field.repeatable && (
            <div>
              <EuiButtonEmpty
                aria-label={formatMessage(
                  {
                    defaultMessage: 'Repetir o campo {field}',
                    id: 'cataloging.form.datafield.repeat.label',
                  },
                  { field: label },
                )}
                iconType='plusCircle'
                size='xs'
                onClick={() => dispatch({ type: 'addOccurrence', field })}
              >
                <FormattedMessage
                  defaultMessage='Repetir campo'
                  id='cataloging.form.datafield.repeat'
                />
              </EuiButtonEmpty>
            </div>
          )}
        </EuiFlexGroup>
      </EuiAccordion>
    </EuiPanel>
  )
}

// Re-rendering every field on each keystroke is noticeable on long forms;
// the reducer keeps untouched occurrence arrays referentially stable.
export default memo(DatafieldAccordion)
