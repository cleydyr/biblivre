import {
  EuiAvatar,
  EuiBadge,
  EuiBasicTable,
  EuiButton,
  EuiButtonEmpty,
  EuiButtonIcon,
  EuiCallOut,
  EuiDescriptionList,
  EuiFlexGroup,
  EuiFlexItem,
  EuiFormRow,
  EuiPagination,
  EuiPanel,
  EuiScreenReaderOnly,
  EuiSelect,
  EuiSkeletonText,
  EuiSpacer,
  EuiText,
  EuiTitle,
  EuiToolTip,
} from '@elastic/eui'
import { Fragment } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useUserSearchableFields } from '../../api-helpers/user-searchable-fields/hooks'
import { useLegacyTranslator } from '../../legacy_translations/context'
import {
  getStandardNumbers,
  getUserPhotoUrl,
  useCirculationDateFormat,
  useFineAmountFormat,
} from '../lib'
import { UserStatusBadge } from '../UserBadges'

import LendingSearchBar from './LendingSearchBar'
import {
  getDaysLate,
  getHoldingLabel,
  getOpenLendings,
  isUserBlocked,
} from './lendingState'

import type { EuiBasicTableColumn } from '@elastic/eui'
import type { FC, MouseEvent } from 'react'

import type { HoldingLendingBag } from '../../api-helpers/circulation/response-types'
import type { LendingReader } from '../../api-helpers/lending/response-types'
import type { UserType } from '../../generated-sources'

import type { LendBlockReason } from './lendingState'
import type { CirculationLendingState } from './useCirculationLending'

type Props = {
  readerSearch: CirculationLendingState['readerSearch']
  readerNavigation: CirculationLendingState['readerNavigation']
  currencySymbol: string
  reader: LendingReader | null
  userType: UserType | undefined
  pendingFines: number | undefined
  blockReason: LendBlockReason | null
  receiptCount: number
  isMutating: boolean
  now: Date
  onSelect: (reader: LendingReader) => void
  onClear: () => void
  onRenew: (bag: HoldingLendingBag) => void
  onReturn: (bag: HoldingLendingBag) => void
  onPrintReceipt: () => void
}

const ReaderColumn: FC<Props> = ({
  reader,
  readerSearch,
  onSelect,
  ...props
}) => (
  <Fragment>
    <EuiTitle size='xs'>
      <h2>
        <FormattedMessage
          defaultMessage='Leitor'
          id='circulation.lending.page.reader.title'
        />
      </h2>
    </EuiTitle>
    <EuiSpacer size='s' />
    {reader ? (
      <SelectedReaderPanel reader={reader} {...props} />
    ) : (
      <ReaderSearch readerSearch={readerSearch} onSelect={onSelect} />
    )}
  </Fragment>
)

const ReaderSearch: FC<{
  readerSearch: CirculationLendingState['readerSearch']
  onSelect: (reader: LendingReader) => void
}> = ({ readerSearch, onSelect }) => {
  const { formatMessage } = useIntl()
  const translator = useLegacyTranslator()
  const {
    query,
    setQuery,
    results,
    paging,
    emptyMessage,
    isLoading,
    field,
    setField,
    searchedField,
    inputRef,
    onSearch,
    onClear,
  } = readerSearch
  const { data: searchableFields = [] } = useUserSearchableFields()

  const handleScan = (text: string) => {
    setQuery(text)
    void onSearch(1, text)
  }

  const selectLabel = (name: string) =>
    formatMessage(
      {
        defaultMessage: 'Selecionar {name}',
        id: 'circulation.lending.page.reader.select',
      },
      { name },
    )

  const columns: EuiBasicTableColumn<LendingReader>[] = [
    {
      name: formatMessage({
        defaultMessage: 'Leitor',
        id: 'circulation.lending.page.reader.name',
      }),
      render: ({ user, lendingInfo }: LendingReader) => (
        <EuiFlexGroup direction='column' gutterSize='xs' responsive={false}>
          <EuiFlexItem grow={false}>
            <EuiText size='s'>
              <strong>{user.name}</strong>
            </EuiText>
            <EuiText color='subdued' size='xs'>
              <FormattedMessage
                defaultMessage='{enrollment} · {type} · {count, plural, =0 {nenhum empréstimo} one {# empréstimo} other {# empréstimos}}'
                id='circulation.lending.page.reader.summary'
                values={{
                  enrollment: user.enrollment || user.id,
                  type: user.type_name,
                  count: lendingInfo?.length ?? 0,
                }}
              />
            </EuiText>
            {searchedField !== '' && getUserField(user, searchedField) && (
              <EuiText size='xs'>
                {translator.getLegacyUserFieldTranslation(searchedField)}:{' '}
                {getUserField(user, searchedField)}
              </EuiText>
            )}
          </EuiFlexItem>
          <EuiFlexItem grow={false}>
            <span>
              <UserStatusBadge status={user.status} />
            </span>
          </EuiFlexItem>
        </EuiFlexGroup>
      ),
    },
    {
      align: 'right',
      width: '48px',
      name: (
        <EuiScreenReaderOnly>
          <span>
            {formatMessage({
              defaultMessage: 'Ações',
              id: 'circulation.lending.page.reader.actions',
            })}
          </span>
        </EuiScreenReaderOnly>
      ),
      render: (row: LendingReader) => (
        <EuiToolTip
          disableScreenReaderOutput
          content={selectLabel(row.user.name)}
        >
          <EuiButtonIcon
            aria-label={selectLabel(row.user.name)}
            display='base'
            iconType='chevronSingleRight'
            size='s'
            onClick={(event: MouseEvent) => {
              // The row is clickable too; avoid selecting twice.
              event.stopPropagation()
              onSelect(row)
            }}
          />
        </EuiToolTip>
      ),
    },
  ]

  return (
    <EuiPanel hasBorder>
      <LendingSearchBar
        autoFocus
        inputRef={inputRef}
        isLoading={isLoading}
        label={formatMessage({
          defaultMessage: 'Buscar leitor',
          id: 'circulation.lending.page.reader.search_label',
        })}
        placeholder={
          field === ''
            ? formatMessage({
                defaultMessage: 'Nome ou matrícula',
                id: 'circulation.lending.page.reader.search_placeholder',
              })
            : translator.getLegacyUserFieldTranslation(field)
        }
        query={query}
        onQueryChange={setQuery}
        onScan={handleScan}
        onSearch={() => void onSearch(1)}
      >
        <EuiFlexItem grow={false}>
          <EuiFormRow
            label={
              <FormattedMessage
                defaultMessage='Campo de busca'
                id='circulation.users.search.field'
              />
            }
          >
            <EuiSelect
              options={[
                {
                  value: '',
                  text: translator.getLegacyTranslation(
                    'search.user.name_or_id',
                  ),
                },
                ...searchableFields.map(({ key }) => ({
                  value: key,
                  text: translator.getLegacyUserFieldTranslation(key),
                })),
              ]}
              value={field}
              onChange={(event) => setField(event.target.value)}
            />
          </EuiFormRow>
        </EuiFlexItem>
      </LendingSearchBar>
      {results !== null && (
        <Fragment>
          <EuiSpacer size='s' />
          <EuiButtonEmpty
            flush='left'
            iconType='cross'
            size='s'
            onClick={onClear}
          >
            <FormattedMessage
              defaultMessage='Limpar busca de leitores'
              id='circulation.lending.page.reader.clear_search'
            />
          </EuiButtonEmpty>
        </Fragment>
      )}
      <EuiSpacer size='m' />
      {results === null ? (
        <EuiText color='subdued' size='s'>
          <FormattedMessage
            defaultMessage='Busque pelo nome ou pela matrícula. Deixe em branco para listar todos os leitores.'
            id='circulation.lending.page.reader.search_hint'
          />
        </EuiText>
      ) : (
        <EuiBasicTable
          columns={columns}
          itemId={({ user }) => String(user.id)}
          items={results}
          loading={isLoading}
          noItemsMessage={
            emptyMessage ??
            formatMessage({
              defaultMessage: 'Nenhum leitor encontrado',
              id: 'circulation.lending.page.reader.no_results',
            })
          }
          rowProps={(row) => ({
            title: selectLabel(row.user.name),
            onClick: () => onSelect(row),
          })}
          tableCaption={formatMessage({
            defaultMessage: 'Leitores encontrados',
            id: 'circulation.lending.page.reader.results_caption',
          })}
        />
      )}
      {paging && paging.pageCount > 1 && (
        <Fragment>
          <EuiSpacer size='m' />
          <EuiFlexGroup justifyContent='center'>
            <EuiPagination
              activePage={paging.page - 1}
              aria-label={formatMessage({
                defaultMessage: 'Páginas de leitores',
                id: 'circulation.lending.page.reader.pagination',
              })}
              pageCount={paging.pageCount}
              onPageClick={(index) => void onSearch(index + 1)}
            />
          </EuiFlexGroup>
        </Fragment>
      )}
    </EuiPanel>
  )
}

const SelectedReaderPanel: FC<
  Omit<Props, 'onSelect' | 'reader' | 'readerSearch'> & {
    reader: LendingReader
  }
> = ({
  reader,
  readerNavigation,
  currencySymbol,
  userType,
  pendingFines,
  blockReason,
  receiptCount,
  isMutating,
  now,
  onClear,
  onRenew,
  onReturn,
  onPrintReceipt,
}) => {
  const { formatMessage } = useIntl()
  const { formatCirculationDate, formatCirculationDateTime } =
    useCirculationDateFormat()
  const formatFineAmount = useFineAmountFormat()
  const { user } = reader
  const openLendings = getOpenLendings(reader)
  const lateCount = openLendings.filter(
    ({ lending }) => lending && getDaysLate(lending, now) > 0,
  ).length
  const isReaderBlocked = isUserBlocked(user)

  const columns: EuiBasicTableColumn<HoldingLendingBag>[] = [
    {
      name: formatMessage({
        defaultMessage: 'Exemplar',
        id: 'circulation.lending.page.lendings.holding',
      }),
      render: ({ biblio, holding, lending }: HoldingLendingBag) => (
        <EuiText size='s'>
          <strong>{biblio?.title}</strong>
          {[
            biblio?.author,
            holding.accession_number,
            [
              biblio?.publication_year,
              holding.shelf_location || biblio?.shelf_location,
              holding.location_d,
            ]
              .filter(Boolean)
              .join(' · '),
            ...getStandardNumbers(biblio, { formatMessage }).map(
              ({ label, value }) => `${label} ${value}`,
            ),
          ]
            .filter(Boolean)
            .map((line) => (
              <div key={line}>{line}</div>
            ))}
          <FormattedMessage
            defaultMessage='Emprestado em {date}'
            id='circulation.lending.page.lendings.lent_at'
            values={{ date: formatCirculationDateTime(lending?.created) }}
          />
        </EuiText>
      ),
    },
    {
      name: formatMessage({
        defaultMessage: 'Devolução prevista',
        id: 'circulation.lending.page.lendings.expected_return',
      }),
      render: ({ lending }: HoldingLendingBag) => {
        const daysLate = lending ? getDaysLate(lending, now) : 0

        return (
          <EuiFlexGroup direction='column' gutterSize='xs' responsive={false}>
            <EuiFlexItem grow={false}>
              {formatCirculationDate(lending?.expectedReturnDate)}
            </EuiFlexItem>
            {daysLate > 0 && (
              <EuiFlexItem grow={false}>
                <EuiBadge color='danger'>
                  <FormattedMessage
                    defaultMessage='{days, plural, one {# dia} other {# dias}} de atraso'
                    id='circulation.lending.page.lendings.days_late'
                    values={{ days: daysLate }}
                  />
                </EuiBadge>
                <EuiText size='xs'>
                  <FormattedMessage
                    defaultMessage='Multa diária: {daily}'
                    id='circulation.lending.page.lendings.daily_fine'
                    values={{
                      daily: formatFineAmount(
                        lending?.dailyFine ?? 0,
                        currencySymbol,
                      ),
                    }}
                  />
                  <br />
                  <FormattedMessage
                    defaultMessage='Multa estimada: {estimated}'
                    id='circulation.lending.page.lendings.estimated_fine'
                    values={{
                      estimated: formatFineAmount(
                        lending?.estimatedFine ?? 0,
                        currencySymbol,
                      ),
                    }}
                  />
                </EuiText>
              </EuiFlexItem>
            )}
          </EuiFlexGroup>
        )
      },
    },
    {
      align: 'right',
      width: '112px',
      name: formatMessage({
        defaultMessage: 'Ações',
        id: 'circulation.lending.page.lendings.actions',
      }),
      render: (bag: HoldingLendingBag) => (
        <EuiFlexGroup
          alignItems='flexEnd'
          direction='column'
          gutterSize='s'
          responsive={false}
        >
          <EuiFlexItem grow={false}>
            <RenewButton
              bag={bag}
              isDisabled={isMutating}
              isReaderBlocked={isReaderBlocked}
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
        </EuiFlexGroup>
      ),
    },
  ]

  return (
    <EuiPanel hasBorder>
      {readerNavigation.total > 1 && (
        <Fragment>
          <ReaderNavigation {...readerNavigation} />
          <EuiSpacer size='s' />
        </Fragment>
      )}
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
            <h3>{user.name}</h3>
          </EuiTitle>
          <EuiText color='subdued' size='s'>
            {user.enrollment || user.id}
          </EuiText>
        </EuiFlexItem>
        <EuiFlexItem grow={false}>
          <EuiButtonEmpty iconType='cross' size='s' onClick={onClear}>
            <FormattedMessage
              defaultMessage='Trocar leitor'
              id='circulation.lending.page.reader.clear'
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
              defaultMessage: 'Tipo',
              id: 'circulation.lending.page.reader.type',
            }),
            description: user.type_name,
          },
          {
            title: formatMessage({
              defaultMessage: 'Situação',
              id: 'circulation.lending.page.reader.status',
            }),
            description: <UserStatusBadge status={user.status} />,
          },
          {
            title: formatMessage({
              defaultMessage: 'Empréstimos',
              id: 'circulation.lending.page.reader.lending_count',
            }),
            description:
              userType?.lendingLimit === undefined
                ? String(openLendings.length)
                : formatMessage(
                    {
                      defaultMessage: '{count} de {limit}',
                      id: 'circulation.lending.page.reader.lending_count_value',
                    },
                    {
                      count: openLendings.length,
                      limit: userType.lendingLimit,
                    },
                  ),
          },
          {
            title: formatMessage({
              defaultMessage: 'Prazo',
              id: 'circulation.lending.page.reader.lending_days',
            }),
            description:
              userType?.lendingTimeLimit === undefined ? (
                <EuiSkeletonText lines={1} size='s' />
              ) : (
                formatMessage(
                  {
                    defaultMessage:
                      '{days, plural, one {# dia} other {# dias}}',
                    id: 'circulation.lending.page.reader.lending_days_value',
                  },
                  { days: userType.lendingTimeLimit },
                )
              ),
          },
          {
            title: formatMessage({
              defaultMessage: 'Multas pendentes',
              id: 'circulation.lending.page.reader.pending_fines',
            }),
            description:
              pendingFines === undefined ? (
                <EuiSkeletonText lines={1} size='s' />
              ) : (
                <EuiText
                  color={pendingFines > 0 ? 'danger' : 'default'}
                  size='s'
                >
                  {formatFineAmount(pendingFines, currencySymbol)}
                </EuiText>
              ),
          },
        ]}
        type='column'
      />

      <ReaderCallOuts
        blockReason={blockReason}
        lateCount={lateCount}
        lendingLimit={userType?.lendingLimit}
      />

      <EuiSpacer size='m' />

      <EuiTitle size='xxs'>
        <h4>
          <FormattedMessage
            defaultMessage='Empréstimos em aberto'
            id='circulation.lending.page.lendings.title'
          />
        </h4>
      </EuiTitle>
      <EuiBasicTable
        columns={columns}
        itemId={({ holding }) => String(holding.id)}
        items={openLendings}
        noItemsMessage={formatMessage({
          defaultMessage: 'Nenhum empréstimo em aberto',
          id: 'circulation.lending.page.lendings.empty',
        })}
        tableCaption={formatMessage({
          defaultMessage: 'Empréstimos em aberto do leitor',
          id: 'circulation.lending.page.lendings.caption',
        })}
      />

      <EuiSpacer size='m' />

      <EuiButton
        hasAriaDisabled
        iconType='document'
        isDisabled={receiptCount === 0 || isMutating}
        onClick={onPrintReceipt}
      >
        <FormattedMessage
          defaultMessage='Imprimir recibo ({count})'
          id='circulation.lending.page.button.receipt'
          values={{ count: receiptCount }}
        />
      </EuiButton>
    </EuiPanel>
  )
}

const ReaderNavigation: FC<CirculationLendingState['readerNavigation']> = ({
  position,
  total,
  hasPrevious,
  hasNext,
  isLoading,
  onPrevious,
  onNext,
}) => {
  const { formatMessage } = useIntl()

  return (
    <nav
      aria-label={formatMessage({
        defaultMessage: 'Leitores da busca',
        id: 'circulation.lending.page.reader.navigation',
      })}
    >
      <EuiFlexGroup
        wrap
        alignItems='center'
        gutterSize='s'
        justifyContent='spaceBetween'
        responsive={false}
      >
        <EuiButtonEmpty
          hasAriaDisabled
          iconType='chevronSingleLeft'
          isDisabled={!hasPrevious || isLoading}
          size='s'
          onClick={onPrevious}
        >
          <FormattedMessage
            defaultMessage='Leitor anterior'
            id='circulation.lending.page.reader.previous'
          />
        </EuiButtonEmpty>
        <EuiText color='subdued' size='xs'>
          <FormattedMessage
            defaultMessage='{position} de {total}'
            id='circulation.lending.page.reader.position'
            values={{ position, total }}
          />
        </EuiText>
        <EuiButtonEmpty
          hasAriaDisabled
          iconSide='right'
          iconType='chevronSingleRight'
          isDisabled={!hasNext || isLoading}
          size='s'
          onClick={onNext}
        >
          <FormattedMessage
            defaultMessage='Próximo leitor'
            id='circulation.lending.page.reader.next'
          />
        </EuiButtonEmpty>
      </EuiFlexGroup>
    </nav>
  )
}

const getUserField = (user: LendingReader['user'], field: string) =>
  (user.fields as Partial<Record<string, string>> | undefined)?.[field]

const ReaderCallOuts: FC<{
  blockReason: LendBlockReason | null
  lateCount: number
  lendingLimit: number | undefined
}> = ({ blockReason, lateCount, lendingLimit }) => (
  <Fragment>
    {blockReason === 'blocked_reader' && (
      <Fragment>
        <EuiSpacer size='m' />
        <EuiCallOut
          announceOnMount
          color='danger'
          iconType='error'
          size='s'
          title={
            <FormattedMessage
              defaultMessage='Leitor bloqueado ou inativo: não pode receber nem renovar empréstimos'
              id='circulation.lending.page.callout.blocked'
            />
          }
        />
      </Fragment>
    )}
    {blockReason === 'limit_reached' && (
      <Fragment>
        <EuiSpacer size='m' />
        <EuiCallOut
          announceOnMount
          color='warning'
          iconType='warning'
          size='s'
          title={
            <FormattedMessage
              defaultMessage='Limite de {limit, plural, one {# empréstimo} other {# empréstimos}} atingido'
              id='circulation.lending.page.callout.limit_reached'
              values={{ limit: lendingLimit }}
            />
          }
        />
      </Fragment>
    )}
    {lateCount > 0 && (
      <Fragment>
        <EuiSpacer size='m' />
        <EuiCallOut
          announceOnMount
          color='warning'
          iconType='clock'
          size='s'
          title={
            <FormattedMessage
              defaultMessage='{count, plural, one {# empréstimo em atraso} other {# empréstimos em atraso}}: a renovação fica indisponível até a devolução'
              id='circulation.lending.page.callout.late'
              values={{ count: lateCount }}
            />
          }
        />
      </Fragment>
    )}
  </Fragment>
)

export const RenewButton: FC<{
  bag: HoldingLendingBag
  isReaderBlocked: boolean
  isDisabled: boolean
  now: Date
  onRenew: (bag: HoldingLendingBag) => void
}> = ({ bag, isReaderBlocked, isDisabled, now, onRenew }) => {
  const { formatMessage } = useIntl()
  const isLate = bag.lending ? getDaysLate(bag.lending, now) > 0 : false

  const button = (
    <EuiButton
      hasAriaDisabled
      aria-label={formatMessage(
        {
          defaultMessage: 'Renovar {holding}',
          id: 'circulation.lending.page.button.renew_label',
        },
        { holding: getHoldingLabel(bag) },
      )}
      isDisabled={isLate || isReaderBlocked || isDisabled}
      size='s'
      onClick={() => onRenew(bag)}
    >
      <FormattedMessage
        defaultMessage='Renovar'
        id='circulation.lending.page.button.renew'
      />
    </EuiButton>
  )

  if (!isLate && !isReaderBlocked) {
    return button
  }

  return (
    <EuiToolTip
      content={
        isLate
          ? formatMessage({
              defaultMessage: 'Empréstimos em atraso não podem ser renovados',
              id: 'circulation.lending.page.renew_disabled.late',
            })
          : formatMessage({
              defaultMessage: 'Leitores bloqueados não podem renovar',
              id: 'circulation.lending.page.renew_disabled.blocked',
            })
      }
    >
      {button}
    </EuiToolTip>
  )
}

export const ReturnButton: FC<{
  bag: HoldingLendingBag
  isDisabled: boolean
  onReturn: (bag: HoldingLendingBag) => void
}> = ({ bag, isDisabled, onReturn }) => {
  const { formatMessage } = useIntl()

  return (
    <EuiButton
      hasAriaDisabled
      aria-label={formatMessage(
        {
          defaultMessage: 'Devolver {holding}',
          id: 'circulation.lending.page.button.return_label',
        },
        { holding: getHoldingLabel(bag) },
      )}
      isDisabled={isDisabled}
      size='s'
      onClick={() => onReturn(bag)}
    >
      <FormattedMessage
        defaultMessage='Devolver'
        id='circulation.lending.page.button.return'
      />
    </EuiButton>
  )
}

export default ReaderColumn
