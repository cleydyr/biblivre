import { EuiFormRow, EuiText } from '@elastic/eui'
import { useCallback, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { LegacyRejectionError } from '../../api-helpers'
import { validateBibliographicMarc } from '../../api-helpers/cataloging'

import MarcCodeEditor from './MarcCodeEditor'
import { formatMarcDiagnostic } from './marcDiagnosticMessages'

import type { FC } from 'react'

import type { MarcDiagnostic } from '../../api-helpers/cataloging/types'

type Props = {
  id?: string
  value: string
  /** Show that the record still needs a 245 line with a title in $a. */
  isTitleMissing?: boolean
  onChange: (value: string) => void
  /** Called with each server check, or `null` when it could not run. */
  onValidated?: (diagnostics: MarcDiagnostic[] | null) => void
}

async function validateMarc(marc: string): Promise<MarcDiagnostic[]> {
  const response = await validateBibliographicMarc(marc)

  if (!response.success) {
    throw new LegacyRejectionError(response.message)
  }

  return response.diagnostics
}

/** Editor for the human-readable MARC representation. */
const MarcEditor: FC<Props> = ({
  id,
  value,
  isTitleMissing = false,
  onChange,
  onValidated,
}) => {
  const intl = useIntl()
  const { formatMessage } = intl
  const [diagnostics, setDiagnostics] = useState<MarcDiagnostic[]>([])

  const errorCount = diagnostics.filter(
    (diagnostic) => diagnostic.severity === 'error',
  ).length
  const warningCount = diagnostics.length - errorCount
  const hasErrors = errorCount > 0

  const formatDiagnostic = useCallback(
    (diagnostic: MarcDiagnostic) => formatMarcDiagnostic(intl, diagnostic),
    [intl],
  )

  const handleValidated = useCallback(
    (result: MarcDiagnostic[] | null) => {
      // A failed check keeps the last known problems rather than hiding them.
      if (result) {
        setDiagnostics(result)
      }

      onValidated?.(result)
    },
    [onValidated],
  )

  const errors = [
    isTitleMissing &&
      formatMessage({
        defaultMessage:
          'Informe o título principal (campo 245, subcampo a) para salvar o registro.',
        id: 'cataloging.marc.title.required',
      }),
    hasErrors &&
      formatMessage(
        {
          defaultMessage:
            '{count, plural, one {# linha impede} other {# linhas impedem}} salvar o registro. Passe o mouse sobre o trecho sublinhado para ver o motivo.',
          id: 'cataloging.marc.errors.blocking',
        },
        { count: errorCount },
      ),
  ].filter((error): error is string => Boolean(error))

  return (
    <EuiFormRow
      fullWidth
      error={errors}
      helpText={
        <EuiText size='xs'>
          <p>
            <FormattedMessage
              defaultMessage='Uma linha por campo: tag, indicadores e subcampos precedidos por | ou $ (ex.: {example}).'
              id='cataloging.marc.help'
              values={{ example: <code>245 10|aDom Casmurro</code> }}
            />
          </p>
          {diagnostics.length > 0 && (
            <p aria-live='polite'>
              <FormattedMessage
                defaultMessage='{errors, plural, =0 {} one {# erro} other {# erros}}{both, select, true {, } other {}}{warnings, plural, =0 {} one {# aviso} other {# avisos}} no registro.'
                id='cataloging.marc.diagnostics.summary'
                values={{
                  errors: errorCount,
                  warnings: warningCount,
                  both: String(errorCount > 0 && warningCount > 0),
                }}
              />
            </p>
          )}
        </EuiText>
      }
      // EuiFormRow passes its id to the editor, which the flyout focuses.
      id={id}
      isInvalid={errors.length > 0}
      label={
        <FormattedMessage
          defaultMessage='Registro em MARC'
          id='cataloging.marc.label'
        />
      }
    >
      <MarcCodeEditor
        aria-label={formatMessage({
          defaultMessage: 'Registro em MARC',
          id: 'cataloging.marc.label',
        })}
        formatDiagnostic={formatDiagnostic}
        isInvalid={errors.length > 0}
        validate={validateMarc}
        value={value}
        onChange={onChange}
        onValidated={handleValidated}
      />
    </EuiFormRow>
  )
}

export default MarcEditor
