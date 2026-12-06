import {
  EuiButton,
  EuiButtonEmpty,
  EuiConfirmModal,
  EuiEmptyPrompt,
  EuiFlexGroup,
  EuiFlexItem,
  EuiFlyout,
  EuiFlyoutBody,
  EuiFlyoutFooter,
  EuiFlyoutHeader,
  EuiFormRow,
  EuiSpacer,
  EuiTab,
  EuiTabs,
  EuiTitle,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { Fragment, useCallback, useReducer, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { LegacyRejectionError } from '../../api-helpers'
import { NEW_RECORD_ID } from '../../api-helpers/cataloging/constants'
import {
  useConvertBibliographicRecordMutation,
  useSaveBibliographicRecordMutation,
} from '../../api-helpers/cataloging/hooks'
import { useCataloguingFormFields } from '../../cataloguing-form-fields/useCataloguingFormFields'
import LoadingState from '../../components/LoadingState'
import TypedEuiSelect from '../../components/TypedEuiSelect'
import { useOpenBibliographicRecord } from '../../search/hooks'
import { getMaterialOptions } from '../../search/materialTypeOptions'
import { useToasts } from '../../toasts/useToasts'
import {
  fromMarcJson,
  getFormFieldsForMaterial,
  recordFormReducer,
  toMarcJson,
  withFormFields,
} from '../form/model'
import RecordFormEditor from '../form/RecordFormEditor'

import MarcEditor from './MarcEditor'

import type { FC } from 'react'

import type {
  CatalogingMaterialType,
  RecordDatabase,
  RecordPayload,
  RecordRepresentation,
} from '../../api-helpers/cataloging/types'
import type { OpenResult } from '../../api-helpers/search/response-types'
import type { CataloguingFormField } from '../../cataloguing-form-fields/types'
import type { RecordFormAction } from '../form/model'

const DEFAULT_MATERIAL_TYPE: CatalogingMaterialType = 'book'

type Props = {
  /** Record to edit; omit to catalogue a new record. */
  recordId?: number
  /** Database new records are saved to. */
  database: RecordDatabase
  onClose: () => void
  onSaved: (record: OpenResult) => void
}

const RecordEditorFlyout: FC<Props> = ({
  recordId,
  database,
  onClose,
  onSaved,
}) => {
  const titleId = useGeneratedHtmlId({ prefix: 'record-editor' })
  const isNew = recordId === undefined

  const record = useOpenBibliographicRecord(recordId ?? NEW_RECORD_ID, {
    enabled: !isNew,
  })
  const formFields = useCataloguingFormFields()

  const renderBody = () => {
    if (record.isError || (record.isSuccess && !record.data.success)) {
      return (
        <EuiEmptyPrompt
          body={
            <FormattedMessage
              defaultMessage='Não foi possível carregar o registro para edição'
              id='cataloging.editor.load_error'
            />
          }
          color='danger'
          iconType='error'
        />
      )
    }

    if (!formFields.isSuccess || (!isNew && !record.data?.success)) {
      return <LoadingState />
    }

    const loaded = record.data?.success ? record.data.data : undefined

    return (
      <RecordEditor
        // Remount when another record is loaded so the editor state resets.
        key={loaded?.id ?? 'new'}
        database={loaded ? toRecordDatabase(loaded.database) : database}
        formFields={formFields.data}
        record={loaded}
        titleId={titleId}
        onClose={onClose}
        onSaved={onSaved}
      />
    )
  }

  return (
    <EuiFlyout ownFocus aria-labelledby={titleId} size='l' onClose={onClose}>
      {renderBody()}
    </EuiFlyout>
  )
}

type EditorProps = {
  record: OpenResult | undefined
  database: RecordDatabase
  formFields: CataloguingFormField[]
  titleId: string
  onClose: () => void
  onSaved: (record: OpenResult) => void
}

const RecordEditor: FC<EditorProps> = ({
  record,
  database,
  formFields,
  titleId,
  onClose,
  onSaved,
}) => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()

  const [materialType, setMaterialType] = useState<CatalogingMaterialType>(
    toMaterialType(record?.material_type),
  )
  const fields = getFormFieldsForMaterial(formFields, materialType)

  const [tab, setTab] = useState<RecordRepresentation>('form')
  const [values, dispatch] = useReducer(recordFormReducer, undefined, () =>
    withFormFields(fromMarcJson(record?.json), fields),
  )
  const [marc, setMarc] = useState(record?.marc ?? '')
  const [isDirty, setDirty] = useState(false)
  const [isConfirmingClose, setConfirmingClose] = useState(false)
  const discardTitleId = useGeneratedHtmlId({ prefix: 'discard-changes' })

  const editForm = useCallback((action: RecordFormAction) => {
    setDirty(true)
    dispatch(action)
  }, [])

  const convert = useConvertBibliographicRecordMutation()
  const save = useSaveBibliographicRecordMutation()

  const buildPayload = (id: number): RecordPayload => ({
    id,
    from: tab,
    data: tab === 'form' ? JSON.stringify(toMarcJson(values)) : marc,
    materialType,
    database,
  })

  const showError = (error: unknown) => {
    showToast({
      id: `cataloging-editor-error-${Date.now()}`,
      title:
        error instanceof LegacyRejectionError
          ? error.message
          : formatMessage({
              defaultMessage: 'Não foi possível concluir a operação',
              id: 'cataloging.editor.error',
            }),
      color: 'danger',
      iconType: 'error',
    })
  }

  const switchTab = async (next: RecordRepresentation) => {
    if (next === tab) {
      return
    }

    try {
      const converted = await convert.mutateAsync(
        buildPayload(record?.id ?? NEW_RECORD_ID),
      )

      if (next === 'marc') {
        setMarc(converted.marc)
      } else {
        dispatch({
          type: 'reset',
          values: withFormFields(fromMarcJson(converted.json), fields),
        })
      }

      setTab(next)
    } catch (error) {
      showError(error)
    }
  }

  const changeMaterialType = (next: CatalogingMaterialType) => {
    setMaterialType(next)
    setDirty(true)
    dispatch({
      type: 'reset',
      values: withFormFields(
        values,
        getFormFieldsForMaterial(formFields, next),
      ),
    })
  }

  const submit = async (saveAsNew: boolean) => {
    try {
      const response = await save.mutateAsync(
        buildPayload(saveAsNew ? NEW_RECORD_ID : (record?.id ?? NEW_RECORD_ID)),
      )

      showToast({
        id: `cataloging-editor-saved-${Date.now()}`,
        title:
          response.message ??
          formatMessage({
            defaultMessage: 'Registro salvo',
            id: 'cataloging.editor.saved',
          }),
        color: 'success',
        iconType: 'check',
      })
      onSaved(response.data)
    } catch (error) {
      showError(error)
    }
  }

  const requestClose = () => {
    if (isDirty) {
      setConfirmingClose(true)
    } else {
      onClose()
    }
  }

  const isBusy = convert.isPending || save.isPending

  return (
    <Fragment>
      <EuiFlyoutHeader hasBorder>
        <EuiFlexGroup alignItems='flexEnd' justifyContent='spaceBetween'>
          <EuiFlexItem>
            <EuiTitle size='m'>
              <h2 id={titleId}>
                {record ? (
                  <FormattedMessage
                    defaultMessage='Editar registro nº {id}'
                    id='cataloging.editor.title.edit'
                    values={{ id: record.id }}
                  />
                ) : (
                  <FormattedMessage
                    defaultMessage='Novo registro bibliográfico'
                    id='cataloging.editor.title.new'
                  />
                )}
              </h2>
            </EuiTitle>
          </EuiFlexItem>
          <EuiFlexItem grow={false}>
            <EuiFormRow
              display='rowCompressed'
              label={
                <FormattedMessage
                  defaultMessage='Tipo de material'
                  id='search.bibliographic.material_type'
                />
              }
            >
              <TypedEuiSelect<CatalogingMaterialType>
                compressed
                options={getMaterialOptions().filter(isCatalogingOption)}
                value={materialType}
                onChange={(event) => changeMaterialType(event.target.value)}
              />
            </EuiFormRow>
          </EuiFlexItem>
        </EuiFlexGroup>
        <EuiSpacer size='s' />
        <EuiTabs bottomBorder={false} css={{ marginBottom: -1 }}>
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
      </EuiFlyoutHeader>
      <EuiFlyoutBody>
        {tab === 'form' ? (
          <RecordFormEditor
            dispatch={editForm}
            fields={fields}
            values={values}
          />
        ) : (
          <MarcEditor
            value={marc}
            onChange={(value) => {
              setDirty(true)
              setMarc(value)
            }}
          />
        )}
      </EuiFlyoutBody>
      <EuiFlyoutFooter>
        <EuiFlexGroup justifyContent='spaceBetween'>
          <EuiFlexItem grow={false}>
            <EuiButtonEmpty iconType='cross' onClick={requestClose}>
              <FormattedMessage
                defaultMessage='Cancelar'
                id='cataloging.editor.cancel'
              />
            </EuiButtonEmpty>
          </EuiFlexItem>
          <EuiFlexItem grow={false}>
            <EuiFlexGroup gutterSize='s' responsive={false}>
              {record && (
                <EuiButton isDisabled={isBusy} onClick={() => submit(true)}>
                  <FormattedMessage
                    defaultMessage='Salvar como novo'
                    id='cataloging.editor.save_as_new'
                  />
                </EuiButton>
              )}
              <EuiButton
                fill
                iconType='save'
                isDisabled={convert.isPending}
                isLoading={save.isPending}
                onClick={() => submit(false)}
              >
                <FormattedMessage
                  defaultMessage='Salvar'
                  id='cataloging.editor.save'
                />
              </EuiButton>
            </EuiFlexGroup>
          </EuiFlexItem>
        </EuiFlexGroup>
      </EuiFlyoutFooter>
      {isConfirmingClose && (
        <EuiConfirmModal
          aria-labelledby={discardTitleId}
          buttonColor='danger'
          cancelButtonText={formatMessage({
            defaultMessage: 'Continuar editando',
            id: 'cataloging.editor.discard.cancel',
          })}
          confirmButtonText={formatMessage({
            defaultMessage: 'Descartar alterações',
            id: 'cataloging.editor.discard.confirm',
          })}
          title={formatMessage({
            defaultMessage: 'Descartar as alterações não salvas?',
            id: 'cataloging.editor.discard.title',
          })}
          titleProps={{ id: discardTitleId }}
          onCancel={() => setConfirmingClose(false)}
          onConfirm={onClose}
        >
          <FormattedMessage
            defaultMessage='As alterações feitas neste registro serão perdidas.'
            id='cataloging.editor.discard.body'
          />
        </EuiConfirmModal>
      )}
    </Fragment>
  )
}

function isCatalogingOption<T extends { value: string }>(
  option: T,
): option is T & { value: CatalogingMaterialType } {
  return option.value !== 'all'
}

function toMaterialType(value: string | undefined): CatalogingMaterialType {
  const option = getMaterialOptions().find(
    (candidate) => candidate.value === value,
  )

  return option && isCatalogingOption(option)
    ? option.value
    : DEFAULT_MATERIAL_TYPE
}

function toRecordDatabase(value: string): RecordDatabase {
  return value as RecordDatabase
}

export default RecordEditorFlyout
