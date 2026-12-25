import { EuiFlexGroup, EuiFlexItem, EuiSpacer, EuiTitle } from '@elastic/eui'
import { useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useReaderReservations } from '../../api-helpers/reservation/hooks'
import { useUserType } from '../../api-helpers/user-type/hooks'
import PageTemplate from '../../components/PageTemplate'

import ReaderPanel from './ReaderPanel'
import ReaderSearch from './ReaderSearch'
import RecordSearch from './RecordSearch'
import ReservationInstructions from './ReservationInstructions'
import { getReserveBlockReason } from './reservationState'
import { columnStyles } from './styles'
import useRecordSearch from './useRecordSearch'
import useReservationActions from './useReservationActions'

import type { ReservationReader } from '../../api-helpers/reservation/response-types'

/** Reservations desk (legacy `circulation/reservation.jsp`). */
const CirculationReservationPage = () => {
  const { formatMessage } = useIntl()
  const [selectedReader, setSelectedReader] =
    useState<ReservationReader | null>(null)
  const [hasClearedReader, setHasClearedReader] = useState(false)
  const { data: freshReader } = useReaderReservations(selectedReader)
  const reader = selectedReader && (freshReader ?? selectedReader)
  const { data: userType } = useUserType(reader?.user.type)
  const recordSearch = useRecordSearch('staff')
  const { reserve, cancel, isReserving } = useReservationActions(
    'staff',
    recordSearch.refresh,
  )

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Reservas',
        id: 'circulation.reservation.page.header',
      })}
    >
      <ReservationInstructions audience='staff' />
      <EuiSpacer size='l' />
      <EuiFlexGroup wrap alignItems='flexStart' gutterSize='l'>
        <EuiFlexItem css={columnStyles}>
          <EuiTitle size='xs'>
            <h2>
              <FormattedMessage
                defaultMessage='Leitor'
                id='circulation.reservation.reader.title'
              />
            </h2>
          </EuiTitle>
          <EuiSpacer size='s' />
          {reader ? (
            <ReaderPanel
              key={reader.user.id}
              reader={reader}
              reservationLimit={userType?.reservationLimit}
              onCancel={cancel}
              onClear={() => {
                setSelectedReader(null)
                setHasClearedReader(true)
              }}
            />
          ) : (
            <ReaderSearch
              focusOnMount={hasClearedReader}
              onSelect={setSelectedReader}
            />
          )}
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
            audience='staff'
            blockReason={getReserveBlockReason(
              reader,
              userType?.reservationLimit,
            )}
            isReserving={isReserving}
            recordSearch={recordSearch}
            onReserve={(record) => {
              if (reader) {
                void reserve(record, reader.user.id)
              }
            }}
          />
        </EuiFlexItem>
      </EuiFlexGroup>
    </PageTemplate>
  )
}

export default CirculationReservationPage
