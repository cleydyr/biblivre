import {
  EuiButton,
  EuiDescriptionList,
  EuiFlexGroup,
  EuiFlexItem,
  EuiPanel,
  EuiSpacer,
  EuiText,
  EuiTitle,
} from '@elastic/eui'
import { Fragment } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { when } from '../../lib/arrays'
import { useCirculationDateFormat } from '../lib'

import type { FC } from 'react'

import type { ReservationInfo } from '../../api-helpers/circulation/response-types'
import type { ReservableRecord } from '../../api-helpers/reservation/response-types'

type Props = {
  record: ReservableRecord
  /** Element that explains why reserving is unavailable, when it is. */
  blockReasonId: string | undefined
  isReserving: boolean
  onReserve: (record: ReservableRecord) => void
}

const RecordCard: FC<Props> = ({
  record,
  blockReasonId,
  isReserving,
  onReserve,
}) => {
  const { formatMessage } = useIntl()
  const title =
    record.title ||
    formatMessage(
      {
        defaultMessage: 'Registro {id}',
        id: 'circulation.reservation.record.untitled',
      },
      { id: record.id },
    )

  return (
    <EuiPanel hasBorder paddingSize='m'>
      <EuiFlexGroup wrap alignItems='flexStart' gutterSize='m'>
        <EuiFlexItem>
          <EuiTitle size='xxs'>
            <h3>{title}</h3>
          </EuiTitle>
          <EuiSpacer size='xs' />
          <EuiDescriptionList
            compressed
            listItems={useRecordDescription(record)}
            type='responsiveColumn'
          />
        </EuiFlexItem>
        <EuiFlexItem grow={false}>
          {/* Stays focusable while unavailable, so the reason can be reached
              and focus is not lost while a reservation is being made. */}
          <EuiButton
            hasAriaDisabled
            aria-describedby={blockReasonId}
            aria-label={formatMessage(
              {
                defaultMessage: 'Reservar {title}',
                id: 'circulation.reservation.button.reserve_label',
              },
              { title },
            )}
            isDisabled={blockReasonId !== undefined || isReserving}
            size='s'
            onClick={() => onReserve(record)}
          >
            <FormattedMessage
              defaultMessage='Reservar'
              id='circulation.reservation.button.reserve'
            />
          </EuiButton>
        </EuiFlexItem>
      </EuiFlexGroup>
      {record.reservationInfo && record.reservationInfo.length > 0 && (
        <RecordReservations reservations={record.reservationInfo} />
      )}
    </EuiPanel>
  )
}

const useRecordDescription = (record: ReservableRecord) => {
  const { formatMessage } = useIntl()

  return [
    ...when(record.author).element((author) => ({
      title: formatMessage({
        defaultMessage: 'Autor',
        id: 'search.bibliographic.author',
      }),
      description: author,
    })),
    ...when(record.publication_year).element((year) => ({
      title: formatMessage({
        defaultMessage: 'Ano de publicação',
        id: 'search.bibliographic.publication_year',
      }),
      description: year,
    })),
    ...when(record.shelf_location).element((location) => ({
      title: formatMessage({
        defaultMessage: 'Localização',
        id: 'search.bibliographic.shelf_location',
      }),
      description: location,
    })),
    ...when(record.isbn).element((isbn) => ({
      title: formatMessage({
        defaultMessage: 'ISBN',
        id: 'search.bibliographic.isbn',
      }),
      description: isbn,
    })),
    ...when(record.issn).element((issn) => ({
      title: formatMessage({
        defaultMessage: 'ISSN',
        id: 'search.bibliographic.issn',
      }),
      description: issn,
    })),
    ...when(record.isrc).element((isrc) => ({
      title: formatMessage({
        defaultMessage: 'ISRC',
        id: 'search.bibliographic.isrc',
      }),
      description: isrc,
    })),
    {
      title: formatMessage({
        defaultMessage: 'Exemplares',
        id: 'circulation.reservation.record.holdings',
      }),
      description: formatMessage(
        {
          defaultMessage:
            '{count} (disponíveis: {available}, emprestados: {lent}, reservas: {reserved})',
          id: 'circulation.reservation.record.holdings_value',
        },
        {
          count: record.holdings_count ?? 0,
          available: record.holdings_available ?? 0,
          lent: record.holdings_lent ?? 0,
          reserved: record.holdings_reserved ?? 0,
        },
      ),
    },
  ]
}

/** Who reserved the record; staff only. */
const RecordReservations: FC<{ reservations: ReservationInfo[] }> = ({
  reservations,
}) => {
  const { formatCirculationDate, formatCirculationDateTime } =
    useCirculationDateFormat()

  return (
    <Fragment>
      <EuiSpacer size='m' />
      <EuiText size='s'>
        <p>
          <strong>
            <FormattedMessage
              defaultMessage='Este registro está reservado para os seguintes leitores:'
              id='circulation.reservation.record.reserved_for'
            />
          </strong>
        </p>
        <ul>
          {reservations.map(({ reservation, user }) => (
            <li key={reservation.id}>
              <FormattedMessage
                defaultMessage='{name} (matrícula {enrollment}, {type}): reservado em {created}, expira em {expires}'
                id='circulation.reservation.record.reserved_for_reader'
                values={{
                  name: user?.name ?? '-',
                  enrollment: user?.enrollment || reservation.userId,
                  type: user?.type_name ?? '-',
                  created: formatCirculationDateTime(reservation.created),
                  expires: formatCirculationDate(reservation.expires),
                }}
              />
            </li>
          ))}
        </ul>
      </EuiText>
    </Fragment>
  )
}

export default RecordCard
