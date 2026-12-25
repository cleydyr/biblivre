import { EuiButton, EuiEmptyPrompt } from '@elastic/eui'
import { FormattedMessage, useIntl } from 'react-intl'
import { useNavigate } from 'react-router-dom'

import PageTemplate from './PageTemplate'

/** Shown for unknown addresses and for pages whose feature is turned off. */
const PageNotFound = () => {
  const { formatMessage } = useIntl()
  const navigate = useNavigate()

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Página não encontrada',
        id: 'app.page_not_found.title',
      })}
    >
      <EuiEmptyPrompt
        actions={
          <EuiButton fill onClick={() => navigate('/spa/search')}>
            <FormattedMessage
              defaultMessage='Ir para a Pesquisa Bibliográfica'
              id='app.go_to_search'
            />
          </EuiButton>
        }
        body={
          <p>
            <FormattedMessage
              defaultMessage='O endereço não existe ou a página não está disponível nesta biblioteca.'
              id='app.page_not_found.body'
            />
          </p>
        }
        color='subdued'
        iconType='magnify'
      />
    </PageTemplate>
  )
}

export default PageNotFound
