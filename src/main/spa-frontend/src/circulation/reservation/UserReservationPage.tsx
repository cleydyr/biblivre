import {
  EuiCallOut,
  EuiFlexGroup,
  EuiFlexItem,
  EuiSkeletonText,
  EuiSpacer,
  EuiTitle,
} from '@elastic/eui'
import { Fragment } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useOwnReservations } from '../../api-helpers/reservation/hooks'
import { useUserType } from '../../api-helpers/user-type/hooks'
import PageTemplate from '../../components/PageTemplate'

import RecordSearch from './RecordSearch'
import ReservationInstructions from './ReservationInstructions'
import ReservationList from './ReservationList'
import { getReserveBlockReason } from './reservationState'
import { columnStyles } from './styles'
import useRecordSearch from './useRecordSearch'
import useReservationActions from './useReservationActions'

import type { FC } from 'react'

import type { ReservationReader } from '../../api-helpers/reservation/response-types'

/** A reader's own reservations (legacy `circulation/user_reservation.jsp`). */
const UserReservationPage = () => {
  const { formatMessage } = useIntl()
  const { data: reader, isPending } = useOwnReservations()

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Reservas do Leitor',
        id: 'circulation.user_reservation.page.header',
      })}
    >
      <OwnReservations isPending={isPending} reader={reader} />
    </PageTemplate>
  )
}

const OwnReservations: FC<{
  isPending: boolean
  reader: ReservationReader | null | undefined
}> = ({ isPending, reader }) => {
  if (isPending) {
    return <EuiSkeletonText lines={4} />
  }

  // undefined: the request failed; null: the login belongs to no reader
  if (reader === undefined) {
    return (
      <EuiCallOut
        announceOnMount
        color='danger'
        iconType='error'
        title={
          <FormattedMessage
            defaultMessage='Não foi possível carregar suas reservas'
            id='circulation.user_reservation.load_failed'
          />
        }
      />
    )
  }

  if (reader === null) {
    return (
      <EuiCallOut
        announceOnMount
        color='warning'
        iconType='user'
        title={
          <FormattedMessage
            defaultMessage='Este login não pertence a um leitor, por isso não pode reservar'
            id='circulation.user_reservation.no_reader'
          />
        }
      />
    )
  }

  return <ReaderReservations reader={reader} />
}

const ReaderReservations: FC<{ reader: ReservationReader }> = ({ reader }) => {
  const { data: userType } = useUserType(reader.user.type)
  const recordSearch = useRecordSearch('self')
  const { reserve, cancel, isReserving } = useReservationActions(
    'self',
    recordSearch.refresh,
  )

  return (
    <Fragment>
      <ReservationInstructions audience='self' />
      <EuiSpacer size='l' />
      <EuiFlexGroup wrap alignItems='flexStart' gutterSize='l'>
        <EuiFlexItem css={columnStyles}>
          <ReservationList
            headingElement='h2'
            limit={userType?.reservationLimit}
            reservations={reader.reservationInfoList ?? []}
            onCancel={cancel}
          />
        </EuiFlexItem>
        <EuiFlexItem css={columnStyles}>
          <EuiTitle size='xs'>
            <h2>
              <FormattedMessage
                defaultMessage='Pesquisar Registro Bibliográfico'
                id='circulation.reservation.record.title'
              />
            </h2>
          </EuiTitle>
          <EuiSpacer size='s' />
          <RecordSearch
            audience='self'
            blockReason={getReserveBlockReason(
              reader,
              userType?.reservationLimit,
            )}
            isReserving={isReserving}
            recordSearch={recordSearch}
            onReserve={(record) => void reserve(record)}
          />
        </EuiFlexItem>
      </EuiFlexGroup>
    </Fragment>
  )
}

export default UserReservationPage
