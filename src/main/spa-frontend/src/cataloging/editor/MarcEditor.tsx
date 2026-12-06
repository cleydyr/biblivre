import { EuiFormRow, EuiText, EuiTextArea, useEuiTheme } from '@elastic/eui'
import { FormattedMessage, useIntl } from 'react-intl'

import type { FC } from 'react'

type Props = {
  value: string
  onChange: (value: string) => void
}

/** Plain-text editor for the human-readable MARC representation. */
const MarcEditor: FC<Props> = ({ value, onChange }) => {
  const { formatMessage } = useIntl()
  const { euiTheme } = useEuiTheme()

  return (
    <EuiFormRow
      fullWidth
      helpText={
        <EuiText size='xs'>
          <FormattedMessage
            defaultMessage='Uma linha por campo: tag, indicadores e subcampos precedidos por | ou $ (ex.: {example}).'
            id='cataloging.marc.help'
            values={{ example: <code>245 10|aDom Casmurro</code> }}
          />
        </EuiText>
      }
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
        resize='vertical'
        spellCheck={false}
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
    </EuiFormRow>
  )
}

export default MarcEditor
