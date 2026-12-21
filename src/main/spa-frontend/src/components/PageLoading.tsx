import { useIntl } from 'react-intl'

import LoadingState from './LoadingState'
import PageTemplate from './PageTemplate'

/** Shown while it is still unknown whether the user may open the page. */
const PageLoading = () => {
  const { formatMessage } = useIntl()

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Carregando página',
        id: 'app.page_loading.title',
      })}
    >
      <LoadingState />
    </PageTemplate>
  )
}

export default PageLoading
