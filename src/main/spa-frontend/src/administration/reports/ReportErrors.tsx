import { EuiCallOut, EuiFlexGroup, EuiFlexItem, EuiSpacer } from '@elastic/eui'
import { Fragment } from 'react'
import { useIntl } from 'react-intl'

type ReportErrorsProps = {
  errors: string[]
}

const ReportErrors = ({ errors }: ReportErrorsProps) => {
  const { formatMessage } = useIntl()

  if (errors.length === 0) {
    return null
  }

  return (
    <Fragment>
      <EuiFlexGroup direction='column' gutterSize='m'>
        {errors.map((error, index) => (
          // The list only grows or is emptied, and the same message can repeat.
          <EuiFlexItem key={index} grow={false}>
            <EuiCallOut
              announceOnMount
              color='danger'
              iconType='error'
              text={<p>{error}</p>}
              title={formatMessage({
                defaultMessage: 'Desculpe. Aconteceu um erro.',
                id: 'app.reports.error.title',
              })}
            />
          </EuiFlexItem>
        ))}
      </EuiFlexGroup>
      <EuiSpacer />
    </Fragment>
  )
}

export default ReportErrors
