import {
  EuiAvatar,
  EuiButtonEmpty,
  EuiDescriptionList,
  EuiFlexGroup,
  EuiFlexItem,
  EuiPanel,
  EuiSpacer,
  EuiTitle,
} from '@elastic/eui'
import { useEffect, useRef } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { getUserPhotoUrl } from '../lib'
import { UserStatusBadge } from '../UserBadges'

import ReservationList from './ReservationList'

import type { FC } from 'react'

import type { ReservationBag } from '../../api-helpers/circulation/response-types'
import type { ReservationReader } from '../../api-helpers/reservation/response-types'

type Props = {
  reader: ReservationReader
  reservationLimit: number | undefined
  onCancel: (bag: ReservationBag) => Promise<boolean>
  onClear: () => void
}

/** The reader staff are reserving for, with their active reservations. */
const ReaderPanel: FC<Props> = ({
  reader,
  reservationLimit,
  onCancel,
  onClear,
}) => {
  const { formatMessage } = useIntl()
  const nameRef = useRef<HTMLHeadingElement>(null)
  const { user } = reader

  // The panel replaces the results table that had the focus.
  useEffect(() => {
    nameRef.current?.focus()
  }, [])

  return (
    <EuiPanel hasBorder>
      <EuiFlexGroup alignItems='center' gutterSize='m' responsive={false}>
        <EuiFlexItem grow={false}>
          {user.photo_id ? (
            <EuiAvatar
              imageUrl={getUserPhotoUrl(user.photo_id)}
              name={user.name}
              size='l'
            />
          ) : (
            <EuiAvatar name={user.name} size='l' />
          )}
        </EuiFlexItem>
        <EuiFlexItem>
          <EuiTitle size='s'>
            <h3 ref={nameRef} tabIndex={-1}>
              {user.name}
            </h3>
          </EuiTitle>
        </EuiFlexItem>
        <EuiFlexItem grow={false}>
          <EuiButtonEmpty iconType='cross' size='s' onClick={onClear}>
            <FormattedMessage
              defaultMessage='Trocar leitor'
              id='circulation.reservation.reader.clear'
            />
          </EuiButtonEmpty>
        </EuiFlexItem>
      </EuiFlexGroup>
      <EuiSpacer size='m' />
      <EuiDescriptionList
        compressed
        listItems={[
          {
            title: formatMessage({
              defaultMessage: 'Matrícula',
              id: 'circulation.reservation.reader.enrollment',
            }),
            description: user.enrollment || user.id,
          },
          {
            title: formatMessage({
              defaultMessage: 'Tipo',
              id: 'circulation.reservation.reader.type',
            }),
            description: user.type_name,
          },
          {
            title: formatMessage({
              defaultMessage: 'Situação',
              id: 'circulation.reservation.reader.status',
            }),
            description: <UserStatusBadge status={user.status} />,
          },
        ]}
        type='responsiveColumn'
      />
      <EuiSpacer size='l' />
      <ReservationList
        headingElement='h4'
        limit={reservationLimit}
        reservations={reader.reservationInfoList ?? []}
        onCancel={onCancel}
      />
    </EuiPanel>
  )
}

export default ReaderPanel
