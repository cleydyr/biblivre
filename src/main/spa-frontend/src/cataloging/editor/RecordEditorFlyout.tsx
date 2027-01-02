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
  EuiNotificationBadge,
  EuiSpacer,
  EuiTab,
  EuiTabs,
  EuiTitle,
  useGeneratedHtmlId,
  useIsWithinBreakpoints,
} from '@elastic/eui'
import {
  Fragment,
  useCallback,
  useEffect,
  useMemo,
  useReducer,
  useState,
} from 'react'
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
  hasTitle,
  marcHasTitle,
  recordFormReducer,
  toMarcJson,
  withFilledFields,
  withFormFields,
} from '../form/model'
import RecordFormEditor from '../form/RecordFormEditor'
import { TitleValidationContext } from '../form/titleValidation'
import HoldingsPanel from '../holdings/HoldingsPanel'

import IsbnLookup from './IsbnLookup'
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

/** What the editor shows: the record itself or its holdings. */
export type RecordEditorView = 'record' | 'holdings'

type Props = {
  /** Record to edit; omit to catalogue a new record. */
  recordId?: number
  /** Opens a saved record on its holdings instead of the record. */
  initialView?: RecordEditorView
  /** Database new records are saved to. */
  database: RecordDatabase
  onClose: () => void
  onSaved: (record: OpenResult) => void
}

const RecordEditorFlyout: FC<Props> = ({
  recordId,
  initialView = 'record',
  database,
  onClose,
  onSaved,
}) => {
  const { formatMessage } = useIntl()
  const titleId = useGeneratedHtmlId({ prefix: 'record-editor' })
  const discardTitleId = useGeneratedHtmlId({ prefix: 'discard-changes' })
  const isNew = recordId === undefined

  // Unsaved edits are guarded here, so every way out (Esc, the close button,
  // Cancelar) asks before discarding them. The record and a holding being
  // edited are saved apart, so saving one must not clear the other.
  const [isRecordDirty, setRecordDirty] = useState(false)
  const [isHoldingDirty, setHoldingDirty] = useState(false)
  const isDirty = isRecordDirty || isHoldingDirty
  const [isConfirmingClose, setConfirmingClose] = useState(false)

  useUnsavedChangesWarning(isDirty)

  const requestClose = () => {
    if (isDirty) {
      setConfirmingClose(true)
    } else {
      onClose()
    }
  }

  const record = useOpenBibliographicRecord(recordId ?? NEW_RECORD_ID, {
    enabled: !isNew,
  })
  const formFields = useCataloguingFormFields()

  // The editor holds the unsaved edits, so once a record is loaded it must stay
  // mounted. A failed refetch keeps the query's data, but a refetch answered
  // with `success: false` replaces it, so the last loaded record is kept here.
  const fetched = record.data?.success ? record.data.data : undefined
  const [lastLoaded, setLastLoaded] = useState(fetched)

  if (fetched && fetched !== lastLoaded) {
    setLastLoaded(fetched)
  }

  const loaded =
    fetched ?? (lastLoaded?.id === recordId ? lastLoaded : undefined)

  const renderBody = () => {
    if (!isNew && !loaded && !record.isPending) {
      return (
        <EuiEmptyPrompt
          actions={[
            <EuiButton
              key='retry'
              color='danger'
              iconType='refresh'
              isLoading={record.isFetching}
              onClick={() => record.refetch()}
            >
              <FormattedMessage
                defaultMessage='Tentar novamente'
                id='cataloging.editor.load_error.retry'
              />
            </EuiButton>,
            <EuiButtonEmpty key='close' onClick={onClose}>
              <FormattedMessage
                defaultMessage='Fechar'
                id='cataloging.editor.load_error.close'
              />
            </EuiButtonEmpty>,
          ]}
          body={
            <p>
              <FormattedMessage
                defaultMessage='Verifique sua conexão e tente novamente. Se o problema continuar, o registro pode ter sido excluído ou movido.'
                id='cataloging.editor.load_error.body'
              />
            </p>
          }
          color='danger'
          iconType='error'
          title={
            <h2 id={titleId}>
              <FormattedMessage
                defaultMessage='Não foi possível carregar o registro'
                id='cataloging.editor.load_error'
              />
            </h2>
          }
        />
      )
    }

    if (!formFields.isSuccess || (!isNew && !loaded)) {
      return <LoadingState />
    }

    return (
      <RecordEditor
        // Remount when another record is loaded so the editor state resets.
        key={loaded?.id ?? 'new'}
        database={loaded ? toRecordDatabase(loaded.database) : database}
        formFields={formFields.data}
        initialView={initialView}
        record={loaded}
        titleId={titleId}
        onEdit={setRecordDirty}
        onHoldingEdit={setHoldingDirty}
        onRequestClose={requestClose}
        onSaved={onSaved}
      />
    )
  }

  return (
    <EuiFlyout
      ownFocus
      aria-labelledby={titleId}
      size='l'
      onClose={requestClose}
    >
      {renderBody()}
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
          defaultFocusedButton='cancel'
          title={formatMessage({
            defaultMessage: 'Descartar as alterações não salvas?',
            id: 'cataloging.editor.discard.title',
          })}
          titleProps={{ id: discardTitleId }}
          onCancel={() => setConfirmingClose(false)}
          onConfirm={onClose}
        >
          {isHoldingDirty ? (
            <FormattedMessage
              defaultMessage='As alterações feitas neste registro e no exemplar em edição serão perdidas.'
              id='cataloging.editor.discard.body.holding'
            />
          ) : (
            <FormattedMessage
              defaultMessage='As alterações feitas neste registro serão perdidas.'
              id='cataloging.editor.discard.body'
            />
          )}
        </EuiConfirmModal>
      )}
    </EuiFlyout>
  )
}

/** Asks the browser to confirm leaving the page while there are unsaved edits. */
function useUnsavedChangesWarning(isDirty: boolean) {
  useEffect(() => {
    if (!isDirty) {
      return
    }

    const warn = (event: BeforeUnloadEvent) => {
      event.preventDefault()
    }

    window.addEventListener('beforeunload', warn)

    return () => window.removeEventListener('beforeunload', warn)
  }, [isDirty])
}

type EditorProps = {
  record: OpenResult | undefined
  database: RecordDatabase
  formFields: CataloguingFormField[]
  initialView: RecordEditorView
  titleId: string
  /** Called with `true` once the record is edited. */
  onEdit: (isDirty: boolean) => void
  /** Called with `true` while a holding has unsaved edits. */
  onHoldingEdit: (isDirty: boolean) => void
  onRequestClose: () => void
  onSaved: (record: OpenResult) => void
}

const RecordEditor: FC<EditorProps> = ({
  record,
  database,
  formFields,
  initialView,
  titleId,
  onEdit,
  onHoldingEdit,
  onRequestClose,
  onSaved,
}) => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()
  const isNarrow = useIsWithinBreakpoints(['xs', 's'])

  const [materialType, setMaterialType] = useState<CatalogingMaterialType>(
    toMaterialType(record?.material_type),
  )
  const fields = getFormFieldsForMaterial(formFields, materialType)

  const [tab, setTab] = useState<RecordRepresentation>('form')
  // Only a saved record has holdings.
  const [view, setView] = useState<RecordEditorView>(
    record ? initialView : 'record',
  )
  const isHoldingsView = view === 'holdings'
  // Set once a save is attempted without a title; the error then follows
  // the field until it is filled in.
  const [showTitleError, setShowTitleError] = useState(false)
  const titleInputId = useGeneratedHtmlId({ prefix: 'record-title' })
  // A stable value keeps every form field from re-rendering on each keystroke.
  const titleValidation = useMemo(
    () => ({ showError: showTitleError, inputId: titleInputId }),
    [showTitleError, titleInputId],
  )
  const marcInputId = useGeneratedHtmlId({ prefix: 'record-marc' })
  const [values, dispatch] = useReducer(recordFormReducer, undefined, () =>
    withFormFields(fromMarcJson(record?.json), fields),
  )
  const [marc, setMarc] = useState(record?.marc ?? '')
  // Lines the server would reject, from the MARC editor's latest live check.
  const [marcErrorCount, setMarcErrorCount] = useState(0)
  const visibleFields = withFilledFields(fields, formFields, values)

  const editForm = useCallback(
    (action: RecordFormAction) => {
      onEdit(true)
      dispatch(action)
    },
    [onEdit],
  )

  const convert = useConvertBibliographicRecordMutation()
  const save = useSaveBibliographicRecordMutation()

  const buildPayload = (id: number): RecordPayload => ({
    id,
    from: tab,
    data: tab === 'form' ? JSON.stringify(toMarcJson(values)) : marc,
    materialType,
    database,
  })

  // The title says what failed; the server's reason, when it gives one, and
  // the reassurance that nothing typed was lost go underneath.
  const showError = (title: string, error: unknown) => {
    showToast({
      id: `cataloging-editor-error-${Date.now()}`,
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
    // Back from the holdings, the record is as it was left.
    setView('record')

    if (next === tab) {
      return
    }

    // The conversion would fail on the lines the editor already flags.
    if (tab === 'marc' && marcErrorCount > 0) {
      focusMarcEditor()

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
      showError(
        next === 'marc'
          ? formatMessage({
              defaultMessage: 'Não foi possível abrir o registro em MARC',
              id: 'cataloging.editor.error.to_marc',
            })
          : formatMessage({
              defaultMessage: 'Não foi possível abrir o registro no formulário',
              id: 'cataloging.editor.error.to_form',
            }),
        error,
      )
    }
  }

  const changeMaterialType = (next: CatalogingMaterialType) => {
    setMaterialType(next)
    onEdit(true)
    dispatch({
      type: 'reset',
      values: withFormFields(
        values,
        getFormFieldsForMaterial(formFields, next),
      ),
    })
  }

  const submit = async (saveAsNew: boolean) => {
    // The editor already says which lines the server would reject.
    if (tab === 'marc' && marcErrorCount > 0) {
      focusMarcEditor()

      return
    }

    const isTitleMissing =
      tab === 'form' ? !hasTitle(values) : !marcHasTitle(marc)

    if (isTitleMissing) {
      setShowTitleError(true)
      // Wait for the error to render, then take the cataloguer to it.
      requestAnimationFrame(() =>
        document
          .getElementById(tab === 'form' ? titleInputId : marcInputId)
          ?.focus(),
      )

      return
    }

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
      // Saved: nothing is left to lose, so closing must not ask.
      onEdit(false)
      onSaved(response.data)
    } catch (error) {
      showError(
        formatMessage({
          defaultMessage: 'Não foi possível salvar o registro',
          id: 'cataloging.editor.error.save',
        }),
        error,
      )
    }
  }

  const isBusy = convert.isPending || save.isPending

  const cancelButton = (
    <EuiButtonEmpty iconType='cross' onClick={onRequestClose}>
      <FormattedMessage
        defaultMessage='Cancelar'
        id='cataloging.editor.cancel'
      />
    </EuiButtonEmpty>
  )

  const closeButton = (
    <EuiButtonEmpty iconType='cross' onClick={onRequestClose}>
      <FormattedMessage defaultMessage='Fechar' id='cataloging.editor.close' />
    </EuiButtonEmpty>
  )

  const saveAsNewButton = record && (
    <EuiButton
      fullWidth={isNarrow}
      isDisabled={isBusy}
      onClick={() => submit(true)}
    >
      <FormattedMessage
        defaultMessage='Salvar como novo'
        id='cataloging.editor.save_as_new'
      />
    </EuiButton>
  )

  const saveButton = (
    <EuiButton
      fill
      fullWidth={isNarrow}
      iconType='save'
      isDisabled={convert.isPending}
      isLoading={save.isPending}
      onClick={() => submit(false)}
    >
      <FormattedMessage defaultMessage='Salvar' id='cataloging.editor.save' />
    </EuiButton>
  )

  const recordBody =
    tab === 'form' ? (
      <TitleValidationContext.Provider value={titleValidation}>
        <IsbnLookup
          formFields={formFields}
          values={values}
          onApply={(next) => {
            onEdit(true)
            dispatch({
              type: 'reset',
              values: withFormFields(next, fields),
            })
          }}
        />
        <RecordFormEditor
          dispatch={editForm}
          fields={visibleFields}
          values={values}
        />
      </TitleValidationContext.Provider>
    ) : (
      <MarcEditor
        id={marcInputId}
        isTitleMissing={showTitleError && !marcHasTitle(marc)}
        value={marc}
        onChange={(value) => {
          onEdit(true)
          setMarc(value)
        }}
        onValidated={(diagnostics) => {
          if (diagnostics) {
            setMarcErrorCount(
              diagnostics.filter(({ severity }) => severity === 'error').length,
            )
          }
        }}
      />
    )

  const recordButtons = isNarrow ? (
    // On phones the buttons stack full width, saving first, so the
    // main action is the easiest to reach and none is pushed off.
    <EuiFlexGroup direction='column' gutterSize='s'>
      {saveButton}
      {saveAsNewButton}
      {cancelButton}
    </EuiFlexGroup>
  ) : (
    <EuiFlexGroup justifyContent='spaceBetween'>
      <EuiFlexItem grow={false}>{cancelButton}</EuiFlexItem>
      <EuiFlexItem grow={false}>
        <EuiFlexGroup gutterSize='s' responsive={false}>
          {saveAsNewButton}
          {saveButton}
        </EuiFlexGroup>
      </EuiFlexItem>
    </EuiFlexGroup>
  )

  return (
    <Fragment>
      <EuiFlyoutHeader hasBorder>
        <EuiFlexGroup alignItems='flexEnd' justifyContent='spaceBetween'>
          <EuiFlexItem>
            <EuiTitle size={isNarrow ? 's' : 'm'}>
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
              css={isHoldingsView ? { visibility: 'hidden' } : undefined}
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
            isSelected={!isHoldingsView && tab === 'form'}
            onClick={() => switchTab('form')}
          >
            <FormattedMessage
              defaultMessage='Formulário'
              id='bibliographic-record.flyout.form'
            />
          </EuiTab>
          <EuiTab
            disabled={isBusy}
            isSelected={!isHoldingsView && tab === 'marc'}
            onClick={() => switchTab('marc')}
          >
            <FormattedMessage
              defaultMessage='MARC'
              id='bibliographic-record.flyout.marc'
            />
          </EuiTab>
          {record && (
            <EuiTab
              append={
                <EuiNotificationBadge color='subdued'>
                  {record.holdings_count}
                </EuiNotificationBadge>
              }
              disabled={isBusy}
              isSelected={isHoldingsView}
              onClick={() => setView('holdings')}
            >
              <FormattedMessage
                defaultMessage='Exemplares'
                id='cataloging.editor.tab.holdings'
              />
            </EuiTab>
          )}
        </EuiTabs>
      </EuiFlyoutHeader>
      <EuiFlyoutBody>
        {isHoldingsView && record ? (
          <HoldingsPanel
            database={database}
            record={record}
            onEdit={onHoldingEdit}
          />
        ) : (
          recordBody
        )}
      </EuiFlyoutBody>
      <EuiFlyoutFooter>
        {isHoldingsView ? (
          // Holdings are saved on their own; the record keeps any edits.
          <EuiFlexGroup justifyContent='flexStart'>{closeButton}</EuiFlexGroup>
        ) : (
          recordButtons
        )}
      </EuiFlyoutFooter>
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
