import {
  EuiBadge,
  EuiButton,
  EuiButtonEmpty,
  EuiCallOut,
  EuiFlexGroup,
  EuiFlexItem,
  EuiPagination,
  EuiPanel,
  EuiSpacer,
  EuiSwitch,
  EuiText,
  EuiTitle,
  EuiToolTip,
} from '@elastic/eui'
import { Fragment } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import HoldingLendingSummary from '../return/HoldingLendingSummary'

import LendingSearchBar from './LendingSearchBar'
import {
  getHoldingLabel,
  getHoldingStatus,
  isOpenLending,
  isReservedForOtherReaders,
  isUserBlocked,
} from './lendingState'
import { RenewButton, ReturnButton } from './ReaderColumn'

import type { FC } from 'react'

import type { HoldingLendingBag } from '../../api-helpers/circulation/response-types'
import type { LendingReader } from '../../api-helpers/lending/response-types'

import type { HoldingStatus, LendBlockReason } from './lendingState'
import type { CirculationLendingState } from './useCirculationLending'

type Props = {
  holdingSearch: CirculationLendingState['holdingSearch']
  reader: LendingReader | null
  blockReason: LendBlockReason | null
  isMutating: boolean
  currencySymbol: string
  now: Date
  onLend: (bag: HoldingLendingBag) => void
  onRenew: (bag: HoldingLendingBag) => void
  onReturn: (bag: HoldingLendingBag) => void
}

const HoldingColumn: FC<Props> = (props) => (
  <Fragment>
    <EuiTitle size='xs'>
      <h2>
        <FormattedMessage
          defaultMessage='Exemplar'
          id='circulation.lending.page.holding.title'
        />
      </h2>
    </EuiTitle>
    <EuiSpacer size='s' />
    <HoldingSearch {...props} />
  </Fragment>
)

const HoldingSearch: FC<Props> = ({ holdingSearch, reader, ...cardProps }) => {
  const { formatMessage } = useIntl()
  const {
    query,
    setQuery,
    notice,
    onlyLent,
    setOnlyLent,
    results,
    paging,
    emptyMessage,
    isLoading,
    inputRef,
    onSearch,
    onClear,
  } = holdingSearch

  const handleScan = (text: string) => {
    setQuery(text)
    void onSearch(1, undefined, text)
  }

  return (
    <EuiPanel hasBorder>
      <LendingSearchBar
        inputRef={inputRef}
        isLoading={isLoading}
        label={formatMessage({
          defaultMessage: 'Buscar exemplar',
          id: 'circulation.lending.page.holding.search_label',
        })}
        placeholder={formatMessage({
          defaultMessage: 'Tombo, título ou autor',
          id: 'circulation.lending.page.holding.search_placeholder',
        })}
        query={query}
        onQueryChange={setQuery}
        onScan={handleScan}
        onSearch={() => void onSearch(1)}
      />
      {notice !== undefined && (
        <EuiText color='warning' size='xs'>
          {notice}
        </EuiText>
      )}
      <EuiSpacer size='s' />
      <EuiSwitch
        compressed
        aria-disabled={isLoading || undefined}
        checked={onlyLent}
        label={formatMessage({
          defaultMessage: 'Listar apenas exemplares emprestados',
          id: 'circulation.lending.page.holding.only_lent',
        })}
        onChange={(event) => setOnlyLent(event.target.checked)}
      />
      <EuiSpacer size='m' />
      {results !== null && (
        <Fragment>
          <EuiButtonEmpty
            flush='left'
            iconType='cross'
            size='s'
            onClick={onClear}
          >
            <FormattedMessage
              defaultMessage='Limpar busca de exemplares'
              id='circulation.lending.page.holding.clear_search'
            />
          </EuiButtonEmpty>
          <EuiSpacer size='s' />
        </Fragment>
      )}
      <HoldingResults
        emptyMessage={emptyMessage}
        paging={paging}
        reader={reader}
        results={results}
        onPageChange={(page) => void onSearch(page)}
        {...cardProps}
      />
    </EuiPanel>
  )
}

const HoldingResults: FC<
  Omit<Props, 'holdingSearch'> & {
    results: HoldingLendingBag[] | null
    paging: CirculationLendingState['holdingSearch']['paging']
    emptyMessage: string | undefined
    onPageChange: (page: number) => void
  }
> = ({ results, paging, emptyMessage, onPageChange, ...cardProps }) => {
  const { formatMessage } = useIntl()

  if (results === null) {
    return (
      <EuiText color='subdued' size='s'>
        {cardProps.reader ? (
          <FormattedMessage
            defaultMessage='Leia o código de barras ou digite o tombo: se apenas um exemplar disponível corresponder, o empréstimo é feito na hora (exceto quando o título está reservado para outros leitores).'
            id='circulation.lending.page.holding.search_hint'
          />
        ) : (
          <FormattedMessage
            defaultMessage='Para emprestar, selecione antes um leitor. Para renovar ou devolver, basta buscar o exemplar.'
            id='circulation.lending.page.holding.no_reader_hint'
          />
        )}
      </EuiText>
    )
  }

  if (results.length === 0) {
    return (
      <EuiText color='subdued' size='s'>
        {emptyMessage ??
          formatMessage({
            defaultMessage: 'Nenhum exemplar encontrado',
            id: 'circulation.lending.page.holding.no_results',
          })}
      </EuiText>
    )
  }

  return (
    <Fragment>
      <EuiText color='subdued' size='xs'>
        <FormattedMessage
          defaultMessage='{count, plural, one {# exemplar} other {# exemplares}}'
          id='circulation.lending.page.holding.result_count'
          values={{ count: paging?.total ?? results.length }}
        />
      </EuiText>
      <EuiSpacer size='s' />
      <EuiFlexGroup direction='column' gutterSize='s'>
        {results.map((bag) => (
          <EuiFlexItem key={bag.holding.id} grow={false}>
            <HoldingCard bag={bag} {...cardProps} />
          </EuiFlexItem>
        ))}
      </EuiFlexGroup>
      {paging && paging.pageCount > 1 && (
        <Fragment>
          <EuiSpacer size='m' />
          <EuiFlexGroup justifyContent='center'>
            <EuiPagination
              activePage={paging.page - 1}
              aria-label={formatMessage({
                defaultMessage: 'Páginas de exemplares',
                id: 'circulation.lending.page.holding.pagination',
              })}
              pageCount={paging.pageCount}
              onPageClick={(index) => onPageChange(index + 1)}
            />
          </EuiFlexGroup>
        </Fragment>
      )}
    </Fragment>
  )
}

const HoldingCard: FC<
  Omit<Props, 'holdingSearch'> & {
    bag: HoldingLendingBag
  }
> = ({
  bag,
  reader,
  currencySymbol,
  blockReason,
  isMutating,
  now,
  onLend,
  onRenew,
  onReturn,
}) => {
  const status = getHoldingStatus(bag, reader?.user.id)
  // Only open lendings matter here; hide the last closed one.
  const summaryBag = isOpenLending(bag.lending)
    ? bag
    : { ...bag, user: undefined, lending: undefined }

  return (
    <EuiPanel hasBorder paddingSize='m'>
      <HoldingLendingSummary
        currencySymbol={currencySymbol}
        holdingLendingBag={summaryBag}
      />
      {status === 'available' && isReservedForOtherReaders(bag, reader) && (
        <Fragment>
          <EuiSpacer size='s' />
          <ReservedForOtherReadersCallOut
            reservationCount={bag.biblio?.holdings_reserved ?? 0}
          />
        </Fragment>
      )}
      <EuiSpacer size='s' />
      <EuiFlexGroup wrap alignItems='center' gutterSize='s' responsive={false}>
        <EuiFlexItem grow={false}>
          <HoldingStatusBadge status={status} />
        </EuiFlexItem>
        {status === 'available' && (
          <EuiFlexItem grow={false}>
            <LendButton
              bag={bag}
              blockReason={blockReason}
              isDisabled={isMutating}
              onLend={onLend}
            />
          </EuiFlexItem>
        )}
        {isOpenLending(bag.lending) && (
          <Fragment>
            <EuiFlexItem grow={false}>
              <RenewButton
                bag={bag}
                isDisabled={isMutating}
                isReaderBlocked={isUserBlocked(bag.user)}
                now={now}
                onRenew={onRenew}
              />
            </EuiFlexItem>
            <EuiFlexItem grow={false}>
              <ReturnButton
                bag={bag}
                isDisabled={isMutating}
                onReturn={onReturn}
              />
            </EuiFlexItem>
          </Fragment>
        )}
      </EuiFlexGroup>
    </EuiPanel>
  )
}

const ReservedForOtherReadersCallOut: FC<{ reservationCount: number }> = ({
  reservationCount,
}) => (
  <EuiCallOut
    color='warning'
    iconType='calendar'
    size='s'
    text={
      <p>
        <FormattedMessage
          defaultMessage='{count, plural, one {Há # reserva ativa} other {Há # reservas ativas}} e todos os exemplares disponíveis deste título estão reservados para outros leitores. O empréstimo pode ser feito, mas confira as reservas antes.'
          id='circulation.lending.page.reserved.body'
          values={{ count: reservationCount }}
        />
      </p>
    }
    title={
      <FormattedMessage
        defaultMessage='Título reservado para outros leitores'
        id='circulation.lending.page.reserved.title'
      />
    }
  />
)

const HoldingStatusBadge: FC<{ status: HoldingStatus }> = ({ status }) => {
  switch (status) {
    case 'available':
      return (
        <EuiBadge color='success'>
          <FormattedMessage
            defaultMessage='Disponível'
            id='circulation.lending.page.status.available'
          />
        </EuiBadge>
      )
    case 'lent':
      return (
        <EuiBadge color='warning'>
          <FormattedMessage
            defaultMessage='Emprestado'
            id='circulation.lending.page.status.lent'
          />
        </EuiBadge>
      )
    case 'lent_to_reader':
      return (
        <EuiBadge color='primary'>
          <FormattedMessage
            defaultMessage='Emprestado a este leitor'
            id='circulation.lending.page.status.lent_to_reader'
          />
        </EuiBadge>
      )
    case 'lent_to_other':
      return (
        <EuiBadge color='warning'>
          <FormattedMessage
            defaultMessage='Emprestado a outro leitor'
            id='circulation.lending.page.status.lent_to_other'
          />
        </EuiBadge>
      )
    case 'unavailable':
      return (
        <EuiBadge color='hollow'>
          <FormattedMessage
            defaultMessage='Indisponível para empréstimo'
            id='circulation.lending.page.status.unavailable'
          />
        </EuiBadge>
      )
  }
}

const LendButton: FC<{
  bag: HoldingLendingBag
  blockReason: LendBlockReason | null
  isDisabled: boolean
  onLend: (bag: HoldingLendingBag) => void
}> = ({ bag, blockReason, isDisabled, onLend }) => {
  const { formatMessage } = useIntl()

  const button = (
    <EuiButton
      fill
      hasAriaDisabled
      aria-label={formatMessage(
        {
          defaultMessage: 'Emprestar {holding}',
          id: 'circulation.lending.page.button.lend_label',
        },
        { holding: getHoldingLabel(bag) },
      )}
      isDisabled={blockReason !== null || isDisabled}
      size='s'
      onClick={() => onLend(bag)}
    >
      <FormattedMessage
        defaultMessage='Emprestar'
        id='circulation.lending.page.button.lend'
      />
    </EuiButton>
  )

  if (blockReason === null) {
    return button
  }

  const reasons: Record<LendBlockReason, string> = {
    no_reader: formatMessage({
      defaultMessage: 'Selecione primeiro um leitor',
      id: 'circulation.lending.page.lend_disabled.no_reader',
    }),
    blocked_reader: formatMessage({
      defaultMessage: 'O leitor está bloqueado ou inativo',
      id: 'circulation.lending.page.lend_disabled.blocked',
    }),
    limit_reached: formatMessage({
      defaultMessage: 'O leitor atingiu o limite de empréstimos',
      id: 'circulation.lending.page.lend_disabled.limit',
    }),
  }

  return <EuiToolTip content={reasons[blockReason]}>{button}</EuiToolTip>
}

export default HoldingColumn
