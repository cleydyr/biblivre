import {
  EuiButton,
  EuiConfirmModal,
  EuiDescriptionList,
  EuiFlexGroup,
  EuiFlexItem,
  EuiPanel,
  EuiSpacer,
  EuiText,
  EuiTitle,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { Fragment, useRef, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import {
  formatCirculationDate,
  formatCirculationDateTime,
  useBiblioDescriptionListItems,
} from '../lib'

import { listStyles } from './styles'

import type { FC } from 'react'

import type { ReservationBag } from '../../api-helpers/circulation/response-types'

type Props = {
  reservations: ReservationBag[]
  /** How many reservations the reader's type allows, once known. */
  limit: number | undefined
  headingElement: 'h2' | 'h4'
  /** Resolves to whether the reservation is gone. */
  onCancel: (bag: ReservationBag) => Promise<boolean>
}

const ReservationList: FC<Props> = ({
  reservations,
  limit,
  headingElement: Heading,
  onCancel,
}) => {
  const headingRef = useRef<HTMLHeadingElement>(null)
  const [bagToCancel, setBagToCancel] = useState<ReservationBag | null>(null)

  return (
    <Fragment>
      <EuiTitle size='xs'>
        <Heading ref={headingRef} tabIndex={-1}>
          {limit === undefined ? (
            <FormattedMessage
              defaultMessage='Registros reservados: {count}'
              id='circulation.reservation.list.title'
              values={{ count: reservations.length }}
            />
          ) : (
            <FormattedMessage
              defaultMessage='Registros reservados: {count} de {limit}'
              id='circulation.reservation.list.title_with_limit'
              values={{ count: reservations.length, limit }}
            />
          )}
        </Heading>
      </EuiTitle>
      <EuiSpacer size='s' />
      {reservations.length === 0 ? (
        <EuiText color='subdued' size='s'>
          <p>
            <FormattedMessage
              defaultMessage='Nenhuma reserva ativa.'
              id='circulation.reservation.list.empty'
            />
          </p>
        </EuiText>
      ) : (
        <ul css={listStyles}>
          {reservations.map((bag) => (
            <li key={bag.reservation.id}>
              <ReservationCard bag={bag} onCancelClick={setBagToCancel} />
            </li>
          ))}
        </ul>
      )}
      {bagToCancel && (
        <CancelReservationModal
          bag={bagToCancel}
          getFocusTargetAfterCancel={() => headingRef.current}
          onCancel={onCancel}
          onClose={() => setBagToCancel(null)}
        />
      )}
    </Fragment>
  )
}

const ReservationCard: FC<{
  bag: ReservationBag
  onCancelClick: (bag: ReservationBag) => void
}> = ({ bag, onCancelClick }) => {
  const { formatMessage } = useIntl()
  const { biblio, reservation } = bag

  const listItems = [
    ...useBiblioDescriptionListItems(biblio),
    {
      title: formatMessage({
        defaultMessage: 'Data da reserva',
        id: 'circulation.reservation.reserve_date',
      }),
      description: formatCirculationDateTime(reservation.created),
    },
    {
      title: formatMessage({
        defaultMessage: 'Data de expiração',
        id: 'circulation.reservation.expiration_date',
      }),
      description: formatCirculationDate(reservation.expires),
    },
  ]

  return (
    <EuiPanel hasBorder paddingSize='m'>
      <EuiFlexGroup wrap alignItems='flexStart' gutterSize='m'>
        <EuiFlexItem>
          <EuiDescriptionList
            compressed
            listItems={listItems}
            type='responsiveColumn'
          />
        </EuiFlexItem>
        <EuiFlexItem grow={false}>
          <EuiButton
            aria-label={formatMessage(
              {
                defaultMessage: 'Excluir reserva de {title}',
                id: 'circulation.reservation.button.delete_label',
              },
              { title: biblio.title },
            )}
            color='danger'
            size='s'
            onClick={() => onCancelClick(bag)}
          >
            <FormattedMessage
              defaultMessage='Excluir reserva'
              id='circulation.reservation.button.delete'
            />
          </EuiButton>
        </EuiFlexItem>
      </EuiFlexGroup>
    </EuiPanel>
  )
}

const CancelReservationModal: FC<{
  bag: ReservationBag
  getFocusTargetAfterCancel: () => HTMLElement | null
  onCancel: Props['onCancel']
  onClose: () => void
}> = ({ bag, getFocusTargetAfterCancel, onCancel, onClose }) => {
  const { formatMessage } = useIntl()
  const titleId = useGeneratedHtmlId()
  const [isCancelling, setIsCancelling] = useState(false)
  const isCancelled = useRef(false)

  // The button that opened the dialog goes away with the reservation, so
  // focus moves to the list heading instead of being lost.
  const returnFocus = () => {
    if (!isCancelled.current) {
      return true
    }

    getFocusTargetAfterCancel()?.focus()

    return false
  }

  return (
    <EuiConfirmModal
      aria-labelledby={titleId}
      buttonColor='danger'
      cancelButtonText={formatMessage({
        defaultMessage: 'Manter reserva',
        id: 'circulation.reservation.cancel_modal.keep',
      })}
      confirmButtonText={formatMessage({
        defaultMessage: 'Excluir reserva',
        id: 'circulation.reservation.button.delete',
      })}
      focusTrapProps={{ returnFocus }}
      isLoading={isCancelling}
      title={formatMessage({
        defaultMessage: 'Excluir reserva?',
        id: 'circulation.reservation.cancel_modal.title',
      })}
      titleProps={{ id: titleId }}
      onCancel={() => {
        // Closing now would let the pending request close a later dialog.
        if (!isCancelling) {
          onClose()
        }
      }}
      onConfirm={() => {
        setIsCancelling(true)
        void onCancel(bag).then((cancelled) => {
          isCancelled.current = cancelled
          onClose()
        })
      }}
    >
      <p>
        <FormattedMessage
          defaultMessage='A reserva de “{title}” será excluída. Quem quiser o registro depois terá que reservar de novo.'
          id='circulation.reservation.cancel_modal.body'
          values={{ title: bag.biblio.title }}
        />
      </p>
    </EuiConfirmModal>
  )
}

export default ReservationList
