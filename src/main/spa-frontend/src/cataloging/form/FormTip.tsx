import { EuiCallOut } from '@elastic/eui'
import { useState } from 'react'
import { FormattedMessage } from 'react-intl'

import type { FC } from 'react'

const STORAGE_KEY = 'biblivre.cataloging.formTipDismissed'

function isDismissed() {
  try {
    return localStorage.getItem(STORAGE_KEY) === 'true'
  } catch {
    // Storage can be unavailable (private mode, blocked cookies); the tip
    // then shows each time, which is harmless.
    return false
  }
}

/**
 * A one-time explanation of how the form is organised, for cataloguers who
 * do not know MARC. Once dismissed it stays hidden in this browser.
 */
const FormTip: FC = () => {
  const [isVisible, setVisible] = useState(() => !isDismissed())

  if (!isVisible) {
    return null
  }

  return (
    <EuiCallOut
      iconType='info'
      size='s'
      text={
        <p>
          <FormattedMessage
            defaultMessage='Os campos mais usados já estão abertos, agrupados por área. Os demais ficam recolhidos: abra-os quando precisar ou use o filtro para encontrar um campo pelo nome ou número. Só o título principal é obrigatório.'
            id='cataloging.form.tip.body'
          />
        </p>
      }
      title={
        <FormattedMessage
          defaultMessage='Como preencher o formulário'
          id='cataloging.form.tip.title'
        />
      }
      onDismiss={() => {
        setVisible(false)
        try {
          localStorage.setItem(STORAGE_KEY, 'true')
        } catch {
          // Nothing to do: the tip is hidden for this session anyway.
        }
      }}
    />
  )
}

export default FormTip
