import { useIntl } from 'react-intl'

import PageTemplate from '../../components/PageTemplate'

import CirculationReturnView from './CirculationReturnView'
import useCirculationReturn from './useCirculationReturn'

const CirculationReturnPage = () => {
  const { formatMessage } = useIntl()
  const returnState = useCirculationReturn()

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Devolução',
        id: 'circulation.return.header',
      })}
    >
      <CirculationReturnView {...returnState} />
    </PageTemplate>
  )
}

export default CirculationReturnPage
