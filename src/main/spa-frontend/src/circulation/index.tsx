import { EuiButton, EuiFlexGroup, EuiFlexItem } from '@elastic/eui'
import { FormattedMessage, useIntl } from 'react-intl'

import PageTemplate from '../components/PageTemplate'

import CirculationInstructionsAccordion from './CirculationInstructionsAccordion'
import CirculationUsersControlsAndTable from './CirculationUsersControlsAndTable'
import useCirculationUsersControlsAndTable from './useCirculationUsersControlsAndTable'

const CirculationPage = () => {
  const { formatMessage } = useIntl()
  const controlsAndTable = useCirculationUsersControlsAndTable()

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Circulação',
        id: 'circulation.header.1',
      })}
      rightSideItems={[
        <EuiButton
          key='new-user'
          iconType='plusCircle'
          onClick={controlsAndTable.onCreateUserClick}
        >
          <FormattedMessage
            defaultMessage='Novo usuário'
            id='circulation.user.button.new'
          />
        </EuiButton>,
      ]}
    >
      <EuiFlexGroup>
        <EuiFlexItem>
          <CirculationInstructionsAccordion />
          <CirculationUsersControlsAndTable
            controlsAndTable={controlsAndTable}
          />
        </EuiFlexItem>
      </EuiFlexGroup>
    </PageTemplate>
  )
}

export default CirculationPage
