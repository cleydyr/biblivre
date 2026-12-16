import {
  EuiBadge,
  EuiConfirmModal,
  EuiFieldText,
  EuiFlexGroup,
  EuiFormAppend,
  EuiFormRow,
  EuiPanel,
  useEuiTheme,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { BarcodeFormat } from '@zxing/library'
import { useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import {
  useIsbnLookupEnabled,
  useLookupBookByIsbnMutation,
} from '../../api-helpers/isbn-lookup/hooks'
import BarcodeScannerButton from '../../components/BarcodeScannerButton'
import { ResponseError } from '../../generated-sources'
import { useToasts } from '../../toasts/useToasts'
import {
  applyIsbnLookup,
  filledTagsToReplace,
  firstIsbnInForm,
  looksLikeIsbn,
  lookupToOccurrences,
  normalizeIsbn,
} from '../form/isbnLookup'

import type { FC, FormEvent } from 'react'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'
import type { IsbnLookupResult } from '../../generated-sources'
import type { RecordFormValues } from '../form/model'

type Props = {
  values: RecordFormValues
  /** Every form field, to give blank indicators the field's default. */
  formFields: CataloguingFormField[]
  onApply: (values: RecordFormValues) => void
}

type PendingLookup = {
  result: IsbnLookupResult
  filledTags: string[]
}

const trimScannedText = (text: string) => text.trim()

// Book barcodes encode the ISBN as EAN-13 (978/979 prefix).
const ISBN_BARCODE_FORMATS = [BarcodeFormat.EAN_13]

/**
 * Fills the form from a book found by ISBN. Shown only when the deployment has
 * a metadata provider configured.
 */
const IsbnLookup: FC<Props> = (props) => {
  const enabled = useIsbnLookupEnabled()

  // A failed check (e.g. no permission to catalogue) hides the lookup too.
  if (enabled.data !== true) {
    return null
  }

  return <IsbnLookupForm {...props} />
}

const IsbnLookupForm: FC<Props> = ({ values, formFields, onApply }) => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()
  const { euiTheme } = useEuiTheme()
  const inputId = useGeneratedHtmlId({ prefix: 'isbn-lookup' })
  const confirmTitleId = useGeneratedHtmlId({ prefix: 'isbn-lookup-confirm' })
  const [isbn, setIsbn] = useState('')
  const [pending, setPending] = useState<PendingLookup>()
  // Format errors show in the field, not in a toast, as EUI recommends.
  const [isInvalid, setIsInvalid] = useState(false)
  const lookup = useLookupBookByIsbnMutation()

  const showWarning = (title: string) =>
    showToast({
      id: `cataloging-isbn-lookup-${Date.now()}`,
      title,
      color: 'warning',
      iconType: 'warning',
    })

  const invalidIsbnMessage = formatMessage({
    defaultMessage: 'Informe um ISBN válido com 10 ou 13 dígitos.',
    id: 'cataloging.isbn_lookup.invalid_isbn',
  })

  const apply = (result: IsbnLookupResult) => {
    onApply(
      applyIsbnLookup(
        values,
        lookupToOccurrences(result.datafields, formFields),
      ),
    )
    setIsbn(result.isbn)
    showToast({
      id: `cataloging-isbn-lookup-${Date.now()}`,
      title: formatMessage({
        defaultMessage:
          'Campos preenchidos a partir do ISBN. Revise-os antes de salvar.',
        id: 'cataloging.isbn_lookup.success',
      }),
      color: 'success',
      iconType: 'check',
    })
  }

  const runLookup = (input: string) => {
    if (lookup.isPending) {
      return
    }

    // The box wins; otherwise the first ISBN already typed in the form.
    const normalized = normalizeIsbn(input.trim() || firstIsbnInForm(values))

    if (!looksLikeIsbn(normalized)) {
      setIsInvalid(true)

      return
    }

    lookup.mutate(normalized, {
      onSuccess: (result) => {
        const filledTags = filledTagsToReplace(
          values,
          lookupToOccurrences(result.datafields, formFields),
        )

        if (filledTags.length > 0) {
          setPending({ result, filledTags })
        } else {
          apply(result)
        }
      },
      onError: (error) => {
        const status =
          error instanceof ResponseError ? error.response.status : undefined

        if (status === 400) {
          setIsInvalid(true)
        } else if (status === 404) {
          showWarning(
            formatMessage({
              defaultMessage: 'ISBN não encontrado no provedor de metadados.',
              id: 'cataloging.isbn_lookup.not_found',
            }),
          )
        } else if (status === 503) {
          // The provider is down or out of quota: retrying won't help.
          showWarning(
            formatMessage({
              defaultMessage:
                'A consulta por ISBN está temporariamente indisponível. Preencha o registro manualmente.',
              id: 'cataloging.isbn_lookup.unavailable',
            }),
          )
        } else {
          showToast({
            id: `cataloging-isbn-lookup-${Date.now()}`,
            title: formatMessage({
              defaultMessage:
                'Não foi possível consultar o ISBN. Tente novamente ou preencha os campos manualmente.',
              id: 'cataloging.isbn_lookup.error',
            }),
            color: 'danger',
            iconType: 'error',
          })
        }
      },
    })
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    runLookup(isbn)
  }

  const handleScan = (text: string) => {
    if (lookup.isPending) {
      return
    }

    setIsbn(text)
    setIsInvalid(false)
    runLookup(text)
  }

  return (
    <EuiPanel
      color='subdued'
      css={{ marginBottom: euiTheme.size.l }}
      hasShadow={false}
      paddingSize='m'
    >
      <form noValidate onSubmit={submit}>
        <EuiFormRow
          fullWidth
          css={{ maxWidth: 480 }}
          error={invalidIsbnMessage}
          helpText={
            <FormattedMessage
              defaultMessage='Busca os dados do livro e preenche o formulário. Deixe em branco para usar o ISBN do campo 020.'
              id='cataloging.isbn_lookup.help'
            />
          }
          isInvalid={isInvalid}
          label={
            <EuiFlexGroup
              alignItems='center'
              component='span'
              gutterSize='s'
              responsive={false}
            >
              <FormattedMessage
                defaultMessage='Preencher por ISBN'
                id='cataloging.isbn_lookup.label'
              />
              {/* Visual cue only; the field's name stays "Preencher por ISBN". */}
              <EuiBadge aria-hidden color='accent'>
                <FormattedMessage
                  defaultMessage='Novo'
                  id='cataloging.isbn_lookup.badge.new'
                />
              </EuiBadge>
            </EuiFlexGroup>
          }
        >
          <EuiFieldText
            fullWidth
            append={[
              // Book barcodes are the ISBN itself (EAN-13). Keep leading
              // zeros: they are significant in an ISBN-10.
              <BarcodeScannerButton
                key='scan'
                display='empty'
                formats={ISBN_BARCODE_FORMATS}
                normalize={trimScannedText}
                onScan={handleScan}
              />,
              <EuiFormAppend
                key='search'
                disabled={lookup.isPending}
                element='button'
                iconLeft='magnify'
                type='submit'
              >
                <FormattedMessage
                  defaultMessage='Buscar'
                  id='cataloging.isbn_lookup.search'
                />
              </EuiFormAppend>,
            ]}
            disabled={lookup.isPending}
            id={inputId}
            inputMode='numeric'
            isInvalid={isInvalid}
            isLoading={lookup.isPending}
            value={isbn}
            onChange={(event) => {
              setIsbn(event.target.value)
              setIsInvalid(false)
            }}
          />
        </EuiFormRow>
      </form>
      {pending && (
        <EuiConfirmModal
          aria-labelledby={confirmTitleId}
          buttonColor='warning'
          cancelButtonText={formatMessage({
            defaultMessage: 'Manter os valores atuais',
            id: 'cataloging.isbn_lookup.confirm.cancel',
          })}
          confirmButtonText={formatMessage({
            defaultMessage: 'Substituir',
            id: 'cataloging.isbn_lookup.confirm.ok',
          })}
          defaultFocusedButton='cancel'
          title={formatMessage({
            defaultMessage: 'Substituir campos?',
            id: 'cataloging.isbn_lookup.confirm.title',
          })}
          titleProps={{ id: confirmTitleId }}
          onCancel={() => setPending(undefined)}
          onConfirm={() => {
            apply(pending.result)
            setPending(undefined)
          }}
        >
          <FormattedMessage
            defaultMessage='Alguns campos encontrados para este ISBN já estão preenchidos e serão substituídos ({tags}).'
            id='cataloging.isbn_lookup.confirm.body'
            values={{ tags: pending.filledTags.join(', ') }}
          />
        </EuiConfirmModal>
      )}
    </EuiPanel>
  )
}

export default IsbnLookup
