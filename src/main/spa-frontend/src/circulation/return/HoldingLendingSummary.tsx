import { EuiDescriptionList, EuiText } from '@elastic/eui'
import { FormattedMessage, useIntl } from 'react-intl'

import { when } from '../../lib/arrays'
import {
  getStandardNumbers,
  useBiblioDescriptionListItems,
  useCirculationDateFormat,
  useFineAmountFormat,
} from '../lib'

import type { FC } from 'react'

import type { HoldingLendingBag } from '../../api-helpers/circulation/response-types'
import type { EuiDescriptionListItem } from '../../components/types'

type Props = {
  holdingLendingBag: HoldingLendingBag
  currencySymbol?: string
}

const HoldingLendingSummary: FC<Props> = ({
  holdingLendingBag,
  currencySymbol = '',
}) => {
  const { formatMessage, formatNumber } = useIntl()
  const { formatCirculationDate, formatCirculationDateTime } =
    useCirculationDateFormat()
  const formatFineAmount = useFineAmountFormat()
  const { biblio, holding, user, lending: anyLending } = holdingLendingBag
  const lateLending =
    anyLending?.daysLate !== undefined && anyLending.daysLate > 0
      ? anyLending
      : undefined
  const shelfLocation = [
    holding.shelf_location || biblio?.shelf_location,
    holding.location_d,
  ]
    .filter(Boolean)
    .join(' ')

  const biblioItems = useBiblioDescriptionListItems(
    biblio ?? {
      title: '',
      author: '',
      publication_year: '',
      shelf_location: '',
    },
    shelfLocation,
  )

  const items: EuiDescriptionListItem[] = [
    ...when(biblio).elements(biblioItems),
    ...getStandardNumbers(biblio, { formatMessage }).map(
      ({ label, value }) => ({
        title: label,
        description: value,
      }),
    ),
    ...when(holding.accession_number).element((accessionNumber) => ({
      title: (
        <FormattedMessage
          defaultMessage='Tombo patrimonial'
          id='search.holding.accession_number'
        />
      ),
      description: accessionNumber,
    })),
    ...when(user?.name).element((userName) => ({
      title: (
        <FormattedMessage
          defaultMessage='Usuário'
          id='circulation.return.user'
        />
      ),
      description: userName,
    })),
    ...when(user).elements(({ id, enrollment, type_name: typeName }) => [
      {
        title: (
          <FormattedMessage
            defaultMessage='Matrícula'
            id='circulation.user.flyout.enrollment'
          />
        ),
        description: enrollment || String(id),
      },
      ...when(typeName).element((name) => ({
        title: (
          <FormattedMessage
            defaultMessage='Tipo'
            id='circulation.user.flyout.type'
          />
        ),
        description: name,
      })),
    ]),
    ...when(holdingLendingBag.lending).element((lending) => ({
      title: (
        <FormattedMessage
          defaultMessage='Data do empréstimo'
          id='circulation.lending.lending_date'
        />
      ),
      description: formatCirculationDateTime(lending.created),
    })),
    ...when(holdingLendingBag.lending?.expectedReturnDate).element(
      (expectedReturnDate) => ({
        title: (
          <FormattedMessage
            defaultMessage='Data prevista para devolução'
            id='circulation.lending.expected_return_date'
          />
        ),
        description: formatCirculationDate(expectedReturnDate),
      }),
    ),
    ...when(lateLending).elements(({ daysLate, dailyFine, estimatedFine }) => [
      {
        title: (
          <FormattedMessage
            defaultMessage='Dias de atraso'
            id='circulation.lending.days_late'
          />
        ),
        description: (
          <EuiText color='danger' size='s'>
            {formatNumber(daysLate ?? 0)}
          </EuiText>
        ),
      },
      {
        title: (
          <FormattedMessage
            defaultMessage='Multa diária'
            id='circulation.lending.daily_fine'
          />
        ),
        description: formatFineAmount(dailyFine ?? 0, currencySymbol),
      },
      {
        title: (
          <FormattedMessage
            defaultMessage='Multa estimada'
            id='circulation.lending.estimated_fine'
          />
        ),
        description: (
          <EuiText color='danger' size='s'>
            {formatFineAmount(estimatedFine ?? 0, currencySymbol)}
          </EuiText>
        ),
      },
    ]),
  ]

  return <EuiDescriptionList listItems={items} type='column' />
}

export default HoldingLendingSummary
