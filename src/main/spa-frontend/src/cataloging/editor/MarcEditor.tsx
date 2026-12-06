import { EuiFormRow, EuiText, EuiTextArea, useEuiTheme } from '@elastic/eui'
import { FormattedMessage, useIntl } from 'react-intl'

import type { FC } from 'react'

type Props = {
  id?: string
  value: string
  /** Show that the record still needs a 245 line with a title in $a. */
  isTitleMissing?: boolean
  onChange: (value: string) => void
}

/** Plain-text editor for the human-readable MARC representation. */
const MarcEditor: FC<Props> = ({
  id,
  value,
  isTitleMissing = false,
  onChange,
}) => {
  const { formatMessage } = useIntl()
  const { euiTheme } = useEuiTheme()

  return (
    <EuiFormRow
      fullWidth
      error={
        isTitleMissing &&
        formatMessage({
          defaultMessage:
            'Informe o título principal (campo 245, subcampo a) para salvar o registro.',
          id: 'cataloging.marc.title.required',
        })
      }
      helpText={
        <EuiText size='xs'>
          <FormattedMessage
            defaultMessage='Uma linha por campo: tag, indicadores e subcampos precedidos por | ou $ (ex.: {example}).'
            id='cataloging.marc.help'
            values={{ example: <code>245 10|aDom Casmurro</code> }}
          />
        </EuiText>
      }
      // EuiFormRow passes its id to the textarea, which the editor focuses.
      id={id}
      isInvalid={isTitleMissing}
      label={
        <FormattedMessage
          defaultMessage='Registro em MARC'
          id='cataloging.marc.label'
        />
      }
    >
      <EuiTextArea
        fullWidth
        aria-label={formatMessage({
          defaultMessage: 'Registro em MARC',
          id: 'cataloging.marc.label',
        })}
        css={{
          fontFamily: euiTheme.font.familyCode,
          minHeight: '60vh',
        }}
        isInvalid={isTitleMissing}
        resize='vertical'
        spellCheck={false}
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
    </EuiFormRow>
  )
}

export default MarcEditor
