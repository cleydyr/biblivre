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
import { useContext } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useLegacyTranslator } from '../../legacy_translations/context'

import { indicatorLabel, indicatorValueLabel, subfieldLabel } from './labels'
import { getIndicatorOptions } from './model'
import { MarcRecordTypeContext } from './recordType'
import { REQUIRED_TITLE } from './sections'
import { TitleValidationContext } from './titleValidation'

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

  // One gap separates every row. Each subfield row sits in its own flex item
  // so EUI's sibling-row margin does not add to the gap (see SubfieldInputs).
  return (
    <EuiFlexGroup direction='column' gutterSize='m'>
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
          <EuiFlexGroup direction='column' gutterSize='m'>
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
  const recordType = useContext(MarcRecordTypeContext)
  const translator = useLegacyTranslator()
  const indicators = (['ind1', 'ind2'] as const).flatMap((indicator) => {
    const options = getIndicatorOptions(field, indicator)

    return options ? [{ indicator, options }] : []
  })

  if (indicators.length === 0) {
    return null
  }

  return (
    // Side by side on wider screens; stacked on phones, where two selects
    // with long labels do not fit in one row.
    <EuiFlexGroup gutterSize='m'>
      {indicators.map(({ indicator, options }) => {
        const index = indicator === 'ind1' ? 1 : 2

        return (
          <EuiFlexItem key={indicator}>
            <EuiFormRow
              display='rowCompressed'
              label={`${indicatorLabel(translator, tag, index, recordType)} (#${index})`}
            >
              <EuiSelect
                compressed
                options={options.map((value) => ({
                  value,
                  text: indicatorValueLabel(
                    translator,
                    tag,
                    index,
                    value,
                    recordType,
                  ),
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
  const titleValidation = useContext(TitleValidationContext)
  const recordType = useContext(MarcRecordTypeContext)
  const translator = useLegacyTranslator()
  const code = subfield.subfield
  const label = subfieldLabel(translator, tag, code, recordType)
  // Only the first title proper is required; repeated 245s are optional.
  const isRequired =
    recordType === 'bibliographic' &&
    tag === REQUIRED_TITLE.tag &&
    code === REQUIRED_TITLE.code &&
    occurrenceIndex === 0
  const isMissing =
    isRequired &&
    titleValidation.showError &&
    values.every((value) => value.trim() === '')
  const requiredError = formatMessage({
    defaultMessage: 'Informe o título principal para salvar o registro.',
    id: 'cataloging.form.title.required',
  })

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

  // The flex item keeps rows from being adjacent siblings: EUI adds a margin
  // between adjacent form rows, which would double the parent's gap.
  return (
    <EuiFlexItem grow={false}>
      <EuiFormRow
        fullWidth
        display='rowCompressed'
        error={isMissing ? requiredError : undefined}
        isInvalid={isMissing}
        label={
          <span>
            {label} <EuiTextColor color='subdued'>(${code})</EuiTextColor>
            {isRequired && (
              <EuiTextColor color='danger'>
                {' '}
                <FormattedMessage
                  defaultMessage='(obrigatório)'
                  id='cataloging.form.required'
                />
              </EuiTextColor>
            )}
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
              aria-required={isRequired && index === 0 ? true : undefined}
              id={
                isRequired && index === 0 ? titleValidation.inputId : undefined
              }
              isInvalid={isMissing}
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
    </EuiFlexItem>
  )
}

export default DatafieldOccurrenceEditor
