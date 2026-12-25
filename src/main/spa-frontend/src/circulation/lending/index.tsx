import { useIntl } from 'react-intl'

import PageTemplate from '../../components/PageTemplate'

import CirculationLendingView from './CirculationLendingView'
import useCirculationLending from './useCirculationLending'

/** Lending desk (legacy `circulation/lending.jsp`). */
const CirculationLendingPage = () => {
  const { formatMessage } = useIntl()
  const lendingState = useCirculationLending()

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Empréstimo',
        id: 'circulation.lending.page.header',
      })}
    >
      <CirculationLendingView {...lendingState} />
    </PageTemplate>
  )
}

export default CirculationLendingPage
