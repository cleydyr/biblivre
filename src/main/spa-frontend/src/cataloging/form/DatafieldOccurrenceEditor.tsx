import {
  EuiAccordion,
  EuiButtonIcon,
  EuiFieldText,
  EuiFlexGroup,
  EuiFlexItem,
  EuiFormRow,
  EuiSelect,
  EuiTextColor,
  EuiToolTip,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { FormattedMessage, useIntl } from 'react-intl'

import { indicatorLabel, indicatorValueLabel, subfieldLabel } from './labels'
import { getIndicatorOptions } from './model'

import type { Dispatch, FC } from 'react'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

import type { DatafieldOccurrence, RecordFormAction } from './model'

type Subfield = CataloguingFormField['subfields'][number]

type Props = {
  field: CataloguingFormField
  occurrence: DatafieldOccurrence
  occurrenceIndex: number
  dispatch: Dispatch<RecordFormAction>
}

const DatafieldOccurrenceEditor: FC<Props> = ({
  field,
  occurrence,
  occurrenceIndex,
  dispatch,
}) => {
  const tag = field.datafield
  const subfields = [...field.subfields].sort(
    (a, b) => a.sortOrder - b.sortOrder,
  )
  const mainSubfields = subfields.filter((subfield) => !subfield.collapsed)
  const extraSubfields = subfields.filter((subfield) => subfield.collapsed)
  const extraSubfieldsId = useGeneratedHtmlId({ prefix: `${tag}-extra` })

  const renderSubfield = (subfield: Subfield) => (
    <SubfieldInputs
      key={subfield.subfield}
      dispatch={dispatch}
      occurrenceIndex={occurrenceIndex}
      subfield={subfield}
      tag={tag}
      values={occurrence.subfields[subfield.subfield] ?? ['']}
    />
  )

  const hasExtraValues = extraSubfields.some((subfield) =>
    (occurrence.subfields[subfield.subfield] ?? []).some(Boolean),
  )

  return (
    <EuiFlexGroup direction='column' gutterSize='s'>
      <IndicatorSelects
        dispatch={dispatch}
        field={field}
        occurrence={occurrence}
        occurrenceIndex={occurrenceIndex}
      />
      {mainSubfields.map(renderSubfield)}
      {extraSubfields.length > 0 && (
        <EuiAccordion
          buttonContent={
            <EuiTextColor color='subdued'>
              <FormattedMessage
                defaultMessage='Outros subcampos ({count})'
                id='cataloging.form.extra_subfields'
                values={{ count: extraSubfields.length }}
              />
            </EuiTextColor>
          }
          id={extraSubfieldsId}
          initialIsOpen={hasExtraValues}
          paddingSize='s'
        >
          <EuiFlexGroup direction='column' gutterSize='s'>
            {extraSubfields.map(renderSubfield)}
          </EuiFlexGroup>
        </EuiAccordion>
      )}
    </EuiFlexGroup>
  )
}

const IndicatorSelects: FC<Props> = ({
  field,
  occurrence,
  occurrenceIndex,
  dispatch,
}) => {
  const tag = field.datafield
  const indicators = (['ind1', 'ind2'] as const).flatMap((indicator) => {
    const options = getIndicatorOptions(field, indicator)

    return options ? [{ indicator, options }] : []
  })

  if (indicators.length === 0) {
    return null
  }

  return (
    <EuiFlexGroup gutterSize='m' responsive={false}>
      {indicators.map(({ indicator, options }) => {
        const index = indicator === 'ind1' ? 1 : 2

        return (
          <EuiFlexItem key={indicator}>
            <EuiFormRow
              display='rowCompressed'
              label={`${indicatorLabel(tag, index)} (#${index})`}
            >
              <EuiSelect
                compressed
                options={options.map((value) => ({
                  value,
                  text: indicatorValueLabel(tag, index, value),
                }))}
                value={occurrence[indicator] ?? options[0]}
                onChange={(event) =>
                  dispatch({
                    type: 'setIndicator',
                    tag,
                    occurrence: occurrenceIndex,
                    indicator,
                    value: event.target.value,
                  })
                }
              />
            </EuiFormRow>
          </EuiFlexItem>
        )
      })}
    </EuiFlexGroup>
  )
}

type SubfieldInputsProps = {
  tag: string
  subfield: Subfield
  values: string[]
  occurrenceIndex: number
  dispatch: Dispatch<RecordFormAction>
}

const SubfieldInputs: FC<SubfieldInputsProps> = ({
  tag,
  subfield,
  values,
  occurrenceIndex,
  dispatch,
}) => {
  const { formatMessage } = useIntl()
  const code = subfield.subfield
  const label = subfieldLabel(tag, code)

  const repeatLabel = formatMessage(
    {
      defaultMessage: 'Repetir {subfield}',
      id: 'cataloging.form.subfield.repeat',
    },
    { subfield: label },
  )

  const removeLabel = formatMessage(
    {
      defaultMessage: 'Remover {subfield}',
      id: 'cataloging.form.subfield.remove',
    },
    { subfield: label },
  )

  // The last value of a repeatable subfield repeats it; the others remove
  // themselves.
  const getAppend = (index: number) => {
    if (!subfield.repeatable) {
      return undefined
    }

    if (index === values.length - 1) {
      return (
        <EuiToolTip disableScreenReaderOutput content={repeatLabel}>
          <EuiButtonIcon
            aria-label={repeatLabel}
            iconType='plusCircle'
            onClick={() =>
              dispatch({
                type: 'addSubfield',
                tag,
                occurrence: occurrenceIndex,
                code,
              })
            }
          />
        </EuiToolTip>
      )
    }

    return (
      <EuiToolTip disableScreenReaderOutput content={removeLabel}>
        <EuiButtonIcon
          aria-label={removeLabel}
          color='danger'
          iconType='minusCircle'
          onClick={() =>
            dispatch({
              type: 'removeSubfield',
              tag,
              occurrence: occurrenceIndex,
              code,
              index,
            })
          }
        />
      </EuiToolTip>
    )
  }

  return (
    <EuiFormRow
      fullWidth
      display='rowCompressed'
      label={
        <span>
          {label} <EuiTextColor color='subdued'>(${code})</EuiTextColor>
        </span>
      }
    >
      <EuiFlexGroup direction='column' gutterSize='xs'>
        {values.map((value, index) => (
          <EuiFieldText
            // Values have no identity of their own; position is the key.
            key={index}
            compressed
            fullWidth
            append={getAppend(index)}
            aria-label={values.length > 1 ? `${label} (${index + 1})` : label}
            value={value}
            onChange={(event) =>
              dispatch({
                type: 'setSubfield',
                tag,
                occurrence: occurrenceIndex,
                code,
                index,
                value: event.target.value,
              })
            }
          />
        ))}
      </EuiFlexGroup>
    </EuiFormRow>
  )
}

export default DatafieldOccurrenceEditor
