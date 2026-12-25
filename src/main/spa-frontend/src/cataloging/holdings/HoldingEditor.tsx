import {
  EuiButton,
  EuiButtonEmpty,
  EuiFlexGroup,
  EuiFlexItem,
  EuiFormRow,
  EuiPanel,
  EuiSpacer,
  EuiTab,
  EuiTabs,
  EuiText,
  EuiTitle,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { useCallback, useReducer, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { LegacyRejectionError } from '../../api-helpers'
import { NEW_RECORD_ID } from '../../api-helpers/cataloging/constants'
import { HOLDING_AVAILABILITIES } from '../../api-helpers/holding/constants'
import {
  useConvertHoldingMutation,
  useSaveHoldingMutation,
} from '../../api-helpers/holding/hooks'
import { HOLDING_FORM_FIELDS } from '../../cataloguing-form-fields/holdingFormFields'
import TypedEuiSelect from '../../components/TypedEuiSelect'
import { useLegacyTranslator } from '../../legacy_translations/context'
import { useToasts } from '../../toasts/useToasts'
import MarcEditor from '../editor/MarcEditor'
import {
  fromMarcJson,
  recordFormReducer,
  toMarcJson,
  withFormFields,
} from '../form/model'
import RecordFormEditor from '../form/RecordFormEditor'
import { MarcRecordTypeContext } from '../form/recordType'

import { availabilityLabel } from './labels'

import type { FC } from 'react'

import type {
  RecordDatabase,
  RecordRepresentation,
} from '../../api-helpers/cataloging/types'
import type {
  HoldingAvailability,
  HoldingPayload,
} from '../../api-helpers/holding/types'
import type { Holding } from '../../api-helpers/search/response-types'
import type { RecordFormAction } from '../form/model'

type Props = {
  /** Holding to edit; omit to add a new one. */
  holding?: Holding
  /** The bibliographic record the holding belongs to. */
  recordId: number
  database: RecordDatabase
  /** Called with `true` once the holding is edited, `false` once saved. */
  onEdit: (isDirty: boolean) => void
  onCancel: () => void
  onSaved: () => void
}

const HoldingEditor: FC<Props> = ({
  holding,
  recordId,
  database,
  onEdit,
  onCancel,
  onSaved,
}) => {
  const { formatMessage } = useIntl()
  const translator = useLegacyTranslator()
  const { showToast } = useToasts()
  const marcInputId = useGeneratedHtmlId({ prefix: 'holding-marc' })

  const [tab, setTab] = useState<RecordRepresentation>('form')
  const [availability, setAvailability] = useState<HoldingAvailability>(
    holding?.availability ?? 'available',
  )
  const [values, dispatch] = useReducer(recordFormReducer, undefined, () =>
    withFormFields(fromMarcJson(holding?.json), HOLDING_FORM_FIELDS),
  )
  const [marc, setMarc] = useState(holding?.marc ?? '')
  const [marcErrorCount, setMarcErrorCount] = useState(0)

  const editForm = useCallback(
    (action: RecordFormAction) => {
      onEdit(true)
      dispatch(action)
    },
    [onEdit],
  )

  const convert = useConvertHoldingMutation()
  const save = useSaveHoldingMutation()

  const buildPayload = (id: number): HoldingPayload => ({
    id,
    recordId,
    from: tab,
    data: tab === 'form' ? JSON.stringify(toMarcJson(values)) : marc,
    availability,
    database,
  })

  const showError = (title: string, error: unknown) => {
    showToast({
      id: `holding-editor-error-${Date.now()}`,
      title,
      text: (
        <p>
          {error instanceof LegacyRejectionError && `${error.message} `}
          <FormattedMessage
            defaultMessage='Suas alterações continuam no editor.'
            id='cataloging.editor.error.kept'
          />
        </p>
      ),
      color: 'danger',
      iconType: 'error',
    })
  }

  const focusMarcEditor = () =>
    requestAnimationFrame(() => document.getElementById(marcInputId)?.focus())

  const switchTab = async (next: RecordRepresentation) => {
    if (next === tab) {
      return
    }

    if (tab === 'marc' && marcErrorCount > 0) {
      focusMarcEditor()

      return
    }

    try {
      const converted = await convert.mutateAsync(
        buildPayload(holding?.id ?? NEW_RECORD_ID),
      )

      if (next === 'marc') {
        setMarc(converted.marc)
      } else {
        dispatch({
          type: 'reset',
          values: withFormFields(
            fromMarcJson(converted.json),
            HOLDING_FORM_FIELDS,
          ),
        })
      }

      setTab(next)
    } catch (error) {
      showError(
        next === 'marc'
          ? formatMessage({
              defaultMessage: 'Não foi possível abrir o exemplar em MARC',
              id: 'cataloging.holding.editor.error.to_marc',
            })
          : formatMessage({
              defaultMessage: 'Não foi possível abrir o exemplar no formulário',
              id: 'cataloging.holding.editor.error.to_form',
            }),
        error,
      )
    }
  }

  const submit = async (saveAsNew: boolean) => {
    if (tab === 'marc' && marcErrorCount > 0) {
      focusMarcEditor()

      return
    }

    try {
      const response = await save.mutateAsync(
        buildPayload(
          saveAsNew ? NEW_RECORD_ID : (holding?.id ?? NEW_RECORD_ID),
        ),
      )

      showToast({
        id: `holding-editor-saved-${Date.now()}`,
        title:
          response.message ??
          formatMessage({
            defaultMessage: 'Exemplar salvo',
            id: 'cataloging.holding.editor.saved',
          }),
        color: 'success',
        iconType: 'check',
      })
      onEdit(false)
      onSaved()
    } catch (error) {
      showError(
        formatMessage({
          defaultMessage: 'Não foi possível salvar o exemplar',
          id: 'cataloging.holding.editor.error.save',
        }),
        error,
      )
    }
  }

  const isBusy = convert.isPending || save.isPending

  return (
    <EuiPanel hasBorder paddingSize='m'>
      <EuiFlexGroup wrap alignItems='flexEnd' justifyContent='spaceBetween'>
        <EuiFlexItem>
          <EuiTitle size='xs'>
            <h3>
              {holding ? (
                <FormattedMessage
                  defaultMessage='Editar exemplar {accessionNumber}'
                  id='cataloging.holding.editor.title.edit'
                  values={{
                    accessionNumber: holding.accession_number || holding.id,
                  }}
                />
              ) : (
                <FormattedMessage
                  defaultMessage='Novo exemplar'
                  id='cataloging.holding.editor.title.new'
                />
              )}
            </h3>
          </EuiTitle>
          {!holding && (
            <EuiText color='subdued' size='xs'>
              <p>
                <FormattedMessage
                  defaultMessage='Deixe o tombo patrimonial em branco para que ele seja gerado ao salvar.'
                  id='cataloging.holding.editor.accession_hint'
                />
              </p>
            </EuiText>
          )}
        </EuiFlexItem>
        <EuiFlexItem grow={false}>
          <EuiFormRow
            display='rowCompressed'
            label={availabilityLabel(translator)}
          >
            <TypedEuiSelect<HoldingAvailability>
              compressed
              options={HOLDING_AVAILABILITIES.map((value) => ({
                value,
                text: availabilityLabel(translator, value),
              }))}
              value={availability}
              onChange={(event) => {
                onEdit(true)
                setAvailability(event.target.value)
              }}
            />
          </EuiFormRow>
        </EuiFlexItem>
      </EuiFlexGroup>
      <EuiSpacer size='s' />
      <EuiTabs size='s'>
        <EuiTab
          disabled={isBusy}
          isSelected={tab === 'form'}
          onClick={() => switchTab('form')}
        >
          <FormattedMessage
            defaultMessage='Formulário'
            id='bibliographic-record.flyout.form'
          />
        </EuiTab>
        <EuiTab
          disabled={isBusy}
          isSelected={tab === 'marc'}
          onClick={() => switchTab('marc')}
        >
          <FormattedMessage
            defaultMessage='MARC'
            id='bibliographic-record.flyout.marc'
          />
        </EuiTab>
      </EuiTabs>
      <EuiSpacer size='m' />
      {tab === 'form' ? (
        <MarcRecordTypeContext.Provider value='holding'>
          <RecordFormEditor
            dispatch={editForm}
            fields={HOLDING_FORM_FIELDS}
            values={values}
          />
        </MarcRecordTypeContext.Provider>
      ) : (
        <MarcEditor
          id={marcInputId}
          value={marc}
          onChange={(value) => {
            onEdit(true)
            setMarc(value)
          }}
          onValidated={(diagnostics) => {
            if (diagnostics) {
              setMarcErrorCount(
                diagnostics.filter(({ severity }) => severity === 'error')
                  .length,
              )
            }
          }}
        />
      )}
      <EuiSpacer size='m' />
      <EuiFlexGroup wrap gutterSize='s' justifyContent='flexEnd'>
        <EuiFlexItem grow={false}>
          <EuiButtonEmpty iconType='cross' onClick={onCancel}>
            <FormattedMessage
              defaultMessage='Cancelar'
              id='cataloging.editor.cancel'
            />
          </EuiButtonEmpty>
        </EuiFlexItem>
        {holding && (
          <EuiFlexItem grow={false}>
            <EuiButton isDisabled={isBusy} onClick={() => submit(true)}>
              <FormattedMessage
                defaultMessage='Salvar como novo'
                id='cataloging.editor.save_as_new'
              />
            </EuiButton>
          </EuiFlexItem>
        )}
        <EuiFlexItem grow={false}>
          <EuiButton
            fill
            iconType='save'
            isDisabled={convert.isPending}
            isLoading={save.isPending}
            onClick={() => submit(false)}
          >
            <FormattedMessage
              defaultMessage='Salvar exemplar'
              id='cataloging.holding.editor.save'
            />
          </EuiButton>
        </EuiFlexItem>
      </EuiFlexGroup>
    </EuiPanel>
  )
}

export default HoldingEditor
