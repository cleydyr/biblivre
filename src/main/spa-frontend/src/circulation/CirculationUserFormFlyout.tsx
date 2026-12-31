import {
  EuiButton,
  EuiButtonEmpty,
  EuiCallOut,
  EuiConfirmModal,
  EuiEmptyPrompt,
  EuiFlexGroup,
  EuiFlexItem,
  EuiFlyout,
  EuiFlyoutBody,
  EuiFlyoutFooter,
  EuiFlyoutHeader,
  EuiSpacer,
  EuiTitle,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { Fragment, useEffect, useMemo, useRef, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import {
  useAddressLookupEnabled,
  useLookupAddressByCepMutation,
} from '../api-helpers/address-lookup/hooks'
import { useSaveCirculationUserMutation } from '../api-helpers/circulation/hooks'
import { useUserFields } from '../api-helpers/user-fields/hooks'
import { useUserTypes } from '../api-helpers/user-type/hooks'
import LoadingState from '../components/LoadingState'
import { ResponseError } from '../generated-sources'
import { useLegacyTranslator } from '../legacy_translations/context'
import { useToasts } from '../toasts/useToasts'

import {
  addressLookupToFieldValues,
  applyAddressLookupValues,
  hasAddressFieldsToOverwrite,
  isValidBrazilianCep,
} from './addressLookupLogic'
import CirculationUserForm from './CirculationUserForm'
import {
  areFormValuesDirty,
  buildSavePayload,
  convertImageFileToJpegBase64,
  createEmptyUserFormValues,
  isAcceptedPhotoType,
  parseServerFieldErrors,
  userFieldsToFormValues,
  userToFormValues,
  validateUserFormValues,
} from './circulationUserFormLogic'

import type { FC } from 'react'

import type { User } from '../api-helpers/circulation/response-types'
import type { AddressLookupResult } from '../generated-sources'

import type { CirculationUserFormValues } from './circulationUserFormLogic'

type Props = {
  mode: 'create' | 'edit'
  user?: User
  onClose: () => void
  onSaved: (user: User) => void
}

const CirculationUserFormFlyout: FC<Props> = ({
  mode,
  user,
  onClose,
  onSaved,
}) => {
  const flyoutTitleId = useGeneratedHtmlId()
  const { formatMessage } = useIntl()
  const translator = useLegacyTranslator()
  const { showToast } = useToasts()

  const {
    data: loadedUserFields,
    isLoading: isFieldsLoading,
    refetch: refetchUserFields,
  } = useUserFields()
  const userFields = loadedUserFields ?? []
  const { data: userTypes = [], isLoading: isTypesLoading } = useUserTypes()
  const { data: addressLookupEnabled = false } = useAddressLookupEnabled()
  const { mutate: lookupAddressByCep, isPending: isAddressLookupLoading } =
    useLookupAddressByCepMutation()

  const { mutate: saveUser, isPending: isSaving } =
    useSaveCirculationUserMutation()

  const defaultTypeId = userTypes.at(0)?.id ?? null

  const [values, setValues] = useState<CirculationUserFormValues>(() =>
    mode === 'edit' && user
      ? userToFormValues(user, userFields)
      : createEmptyUserFormValues(defaultTypeId),
  )
  const [initialValues, setInitialValues] = useState(values)
  const [areFieldTypesApplied, setAreFieldTypesApplied] = useState(
    loadedUserFields !== undefined,
  )
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [saveErrorMessage, setSaveErrorMessage] = useState<string | null>(null)
  const [isCancelConfirmOpen, setIsCancelConfirmOpen] = useState(false)
  const [isPhotoLoading, setIsPhotoLoading] = useState(false)
  const [pendingAddressLookup, setPendingAddressLookup] =
    useState<AddressLookupResult | null>(null)
  const cancelEditingTitleId = useGeneratedHtmlId()
  const overwriteConfirmTitleId = useGeneratedHtmlId()
  const formValuesRef = useRef(values)

  useEffect(() => {
    formValuesRef.current = values
  }, [values])

  // User types load asynchronously: once they arrive, default a new user's
  // type. Adjusting state during render (rather than in an effect) avoids an
  // extra committed render with the stale values.
  if (mode === 'create' && values.type == null && defaultTypeId != null) {
    const nextValues = createEmptyUserFormValues(defaultTypeId)
    setValues(nextValues)
    setInitialValues(nextValues)
  }

  // Likewise, the user's dates can only be told apart from other values once
  // the field types arrive. No field is on screen before that, so there are no
  // edits to lose.
  if (!areFieldTypesApplied && loadedUserFields !== undefined) {
    setAreFieldTypesApplied(true)

    if (mode === 'edit' && user) {
      const fields = userFieldsToFormValues(user, loadedUserFields)
      setValues((currentValues) => ({ ...currentValues, fields }))
      setInitialValues((currentValues) => ({ ...currentValues, fields }))
    }
  }

  const isLoading = isFieldsLoading || isTypesLoading

  // Without the field types, the user's dates would be sent in a format the
  // server rejects, and the fields themselves would be missing from the form.
  const isMissingFields = !isLoading && loadedUserFields === undefined

  const handleCloseRequest = () => {
    if (areFormValuesDirty(values, initialValues)) {
      setIsCancelConfirmOpen(true)
      return
    }

    onClose()
  }

  const handleSave = (saveAsNew: boolean) => {
    const validationErrors = validateUserFormValues(values, userFields)

    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors)
      return
    }

    setFieldErrors({})
    setSaveErrorMessage(null)

    saveUser(buildSavePayload(values, saveAsNew), {
      onSuccess: (response) => {
        if (!response.success) {
          setFieldErrors(parseServerFieldErrors(response.errors))
          setSaveErrorMessage(response.message)
          return
        }

        showToast({
          id: `circulation-user-save-${Date.now()}`,
          title: response.message ?? '',
          color: 'success',
          iconType: 'check',
        })
        onSaved(response.data)
        onClose()
      },
    })
  }

  const applyLookupResult = (result: AddressLookupResult) => {
    const lookupValues = addressLookupToFieldValues(result)
    setValues((currentValues) => ({
      ...currentValues,
      fields: applyAddressLookupValues(currentValues.fields, lookupValues),
    }))

    if (result.incomplete) {
      showToast({
        id: `circulation-user-address-incomplete-${Date.now()}`,
        title: translator.getLegacyTranslation(
          'circulation.user.address_lookup.incomplete',
        ),
        color: 'warning',
        iconType: 'warning',
      })
    }
  }

  const handleAddressLookup = () => {
    const cep = values.fields.address_zip || ''

    if (!isValidBrazilianCep(cep)) {
      showToast({
        id: `circulation-user-address-invalid-${Date.now()}`,
        title: translator.getLegacyTranslation(
          'circulation.user.address_lookup.invalid_cep',
        ),
        color: 'warning',
        iconType: 'warning',
      })
      return
    }

    lookupAddressByCep(cep, {
      onSuccess: (result) => {
        const currentFields = formValuesRef.current.fields
        const lookupValues = addressLookupToFieldValues(result)
        if (hasAddressFieldsToOverwrite(currentFields, lookupValues)) {
          setPendingAddressLookup(result)
          return
        }

        applyLookupResult(result)
      },
      onError: (error) => {
        let title = translator.getLegacyTranslation(
          'circulation.user.address_lookup.error',
        )

        if (error instanceof ResponseError) {
          if (error.response.status === 404) {
            title = translator.getLegacyTranslation(
              'circulation.user.address_lookup.not_found',
            )
          } else if (error.response.status === 400) {
            title = translator.getLegacyTranslation(
              'circulation.user.address_lookup.invalid_cep',
            )
          }
        }

        showToast({
          id: `circulation-user-address-error-${Date.now()}`,
          title,
          color: 'danger',
          iconType: 'warning',
        })
      },
    })
  }

  const handlePhotoSelect = async (file: File | null) => {
    if (!file) {
      setValues((currentValues) => ({
        ...currentValues,
        photoData: null,
        photoPreviewUrl: null,
      }))
      return
    }

    if (!isAcceptedPhotoType(file)) {
      showToast({
        id: `circulation-user-photo-error-${Date.now()}`,
        title: formatMessage({
          defaultMessage: 'Extensão de foto inválida',
          id: 'circulation.user.photo.invalid_type',
        }),
        color: 'warning',
        iconType: 'warning',
      })
      return
    }

    setIsPhotoLoading(true)

    try {
      const { base64, previewUrl } = await convertImageFileToJpegBase64(file)
      setValues((currentValues) => ({
        ...currentValues,
        photoData: base64,
        photoPreviewUrl: previewUrl,
      }))
    } finally {
      setIsPhotoLoading(false)
    }
  }

  const title = useMemo(() => {
    if (mode === 'create') {
      return (
        <FormattedMessage
          defaultMessage='Novo usuário'
          id='circulation.user.button.new'
        />
      )
    }

    return (
      <FormattedMessage
        defaultMessage='Editar usuário'
        id='circulation.user.form.title.edit'
      />
    )
  }, [mode])

  const missingFieldsPrompt = (
    <EuiEmptyPrompt
      actions={
        <EuiButton
          color='danger'
          iconType='refresh'
          onClick={() => refetchUserFields()}
        >
          <FormattedMessage
            defaultMessage='Tentar novamente'
            id='circulation.user.form.load_error.retry'
          />
        </EuiButton>
      }
      body={
        <p>
          <FormattedMessage
            defaultMessage='Verifique sua conexão e tente novamente.'
            id='circulation.user.form.load_error.body'
          />
        </p>
      }
      color='danger'
      iconType='error'
      title={
        <h3>
          <FormattedMessage
            defaultMessage='Não foi possível carregar os campos do formulário'
            id='circulation.user.form.load_error'
          />
        </h3>
      }
    />
  )

  return (
    <Fragment>
      <EuiFlyout
        ownFocus
        aria-labelledby={flyoutTitleId}
        onClose={handleCloseRequest}
      >
        <EuiFlyoutHeader hasBorder>
          <EuiTitle size='m'>
            <h2 id={flyoutTitleId}>{title}</h2>
          </EuiTitle>
        </EuiFlyoutHeader>
        <EuiFlyoutBody>
          {isLoading && <LoadingState />}
          {isMissingFields && missingFieldsPrompt}
          {!isLoading && !isMissingFields && (
            <Fragment>
              {saveErrorMessage ? (
                <Fragment>
                  <EuiCallOut
                    announceOnMount
                    color='danger'
                    title={saveErrorMessage}
                  />
                  <EuiSpacer />
                </Fragment>
              ) : null}
              <CirculationUserForm
                addressLookupEnabled={addressLookupEnabled}
                existingPhotoId={user?.photo_id}
                fieldErrors={fieldErrors}
                fields={userFields}
                isAddressLookupLoading={isAddressLookupLoading}
                isPhotoLoading={isPhotoLoading}
                mode={mode}
                userTypes={userTypes}
                values={values}
                onAddressLookup={handleAddressLookup}
                onChange={setValues}
                onPhotoSelect={handlePhotoSelect}
              />
            </Fragment>
          )}
        </EuiFlyoutBody>
        {!isLoading ? (
          <EuiFlyoutFooter>
            <EuiFlexGroup gutterSize='s' justifyContent='flexEnd'>
              <EuiFlexItem grow={false}>
                <EuiButtonEmpty onClick={handleCloseRequest}>
                  <FormattedMessage
                    defaultMessage='Cancelar'
                    id='common.cancel'
                  />
                </EuiButtonEmpty>
              </EuiFlexItem>
              {mode === 'edit' && !isMissingFields ? (
                <EuiFlexItem grow={false}>
                  <EuiButton
                    isLoading={isSaving}
                    onClick={() => handleSave(true)}
                  >
                    <FormattedMessage
                      defaultMessage='Salvar como Novo'
                      id='common.save_as_new'
                    />
                  </EuiButton>
                </EuiFlexItem>
              ) : null}
              {!isMissingFields ? (
                <EuiFlexItem grow={false}>
                  <EuiButton
                    fill
                    isLoading={isSaving}
                    onClick={() => handleSave(false)}
                  >
                    <FormattedMessage
                      defaultMessage='Salvar'
                      id='common.save'
                    />
                  </EuiButton>
                </EuiFlexItem>
              ) : null}
            </EuiFlexGroup>
          </EuiFlyoutFooter>
        ) : null}
      </EuiFlyout>
      {isCancelConfirmOpen ? (
        <EuiConfirmModal
          aria-labelledby={cancelEditingTitleId}
          cancelButtonText={
            <FormattedMessage defaultMessage='Não' id='common.no' />
          }
          confirmButtonText={
            <FormattedMessage defaultMessage='Sim' id='common.yes' />
          }
          title={
            <FormattedMessage
              defaultMessage='Cancelar edição de usuáro'
              id='circulation.user.confirm_cancel_editing_title'
            />
          }
          titleProps={{ id: cancelEditingTitleId }}
          onCancel={() => setIsCancelConfirmOpen(false)}
          onConfirm={() => {
            setIsCancelConfirmOpen(false)
            onClose()
          }}
        >
          <p>
            <FormattedMessage
              defaultMessage='Você deseja cancelar a edição deste usuário?'
              id='circulation.user.confirm_cancel_editing.1'
            />
          </p>
          <p>
            <FormattedMessage
              defaultMessage='Todas as alterações serão perdidas'
              id='circulation.user.confirm_cancel_editing.2'
            />
          </p>
        </EuiConfirmModal>
      ) : null}
      {pendingAddressLookup ? (
        <EuiConfirmModal
          aria-labelledby={overwriteConfirmTitleId}
          cancelButtonText={
            <FormattedMessage defaultMessage='Não' id='common.no' />
          }
          confirmButtonText={
            <FormattedMessage defaultMessage='Sim' id='common.yes' />
          }
          title={translator.getLegacyTranslation(
            'circulation.user.address_lookup.confirm_overwrite_title',
          )}
          titleProps={{ id: overwriteConfirmTitleId }}
          onCancel={() => setPendingAddressLookup(null)}
          onConfirm={() => {
            applyLookupResult(pendingAddressLookup)
            setPendingAddressLookup(null)
          }}
        >
          <p>
            {translator.getLegacyTranslation(
              'circulation.user.address_lookup.confirm_overwrite_message',
            )}
          </p>
        </EuiConfirmModal>
      ) : null}
    </Fragment>
  )
}

export default CirculationUserFormFlyout
