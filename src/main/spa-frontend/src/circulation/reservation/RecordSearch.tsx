import {
  EuiButton,
  EuiCallOut,
  EuiCheckbox,
  EuiFieldSearch,
  EuiFlexGroup,
  EuiFlexItem,
  EuiForm,
  EuiFormRow,
  EuiPagination,
  EuiPanel,
  EuiScreenReaderLive,
  EuiSelect,
  EuiSpacer,
  EuiText,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { Fragment, useRef, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useLegacyTranslator } from '../../legacy_translations/context'
import MaterialTypeSelect from '../../search/MaterialTypeSelect'

import RecordCard from './RecordCard'
import { listStyles } from './styles'

import type { FC } from 'react'

import type {
  ReservableRecord,
  SuccessfulReservationRecordSearchResponse,
} from '../../api-helpers/reservation/response-types'
import type { BibliographicMaterial } from '../../api-helpers/search/types'

import type { ReserveBlockReason } from './reservationState'
import type { RecordSearchState } from './useRecordSearch'

type ReserveProps = {
  blockReason: ReserveBlockReason | null
  /** Whom the block message talks about. */
  audience: 'staff' | 'self'
  isReserving: boolean
  onReserve: (record: ReservableRecord) => void
}

type Props = ReserveProps & { recordSearch: RecordSearchState }

const RecordSearch: FC<Props> = ({ recordSearch, ...reserveProps }) => {
  const { formatMessage } = useIntl()
  const reservedOnlyId = useGeneratedHtmlId()
  const [query, setQuery] = useState('')
  const [materialType, setMaterialType] = useState<BibliographicMaterial>('all')
  const [reservedOnly, setReservedOnly] = useState(false)
  const { result, isLoading, search } = recordSearch

  return (
    <EuiPanel hasBorder>
      <EuiForm
        aria-label={formatMessage({
          defaultMessage: 'Pesquisar Registro Bibliográfico',
          id: 'circulation.reservation.record.title',
        })}
        component='form'
        role='search'
        onSubmit={(event) => {
          event.preventDefault()
          void search({ query: query.trim(), materialType, reservedOnly })
        }}
      >
        <EuiFormRow
          fullWidth
          helpText={
            <FormattedMessage
              defaultMessage='Deixe em branco para listar todos os registros.'
              id='circulation.reservation.record.search_hint'
            />
          }
          label={
            <FormattedMessage
              defaultMessage='Título, autor, assunto ou ISBN'
              id='circulation.reservation.record.search_label'
            />
          }
        >
          <EuiFieldSearch
            fullWidth
            isClearable={false}
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
        </EuiFormRow>
        <EuiSpacer size='m' />
        <EuiFlexGroup wrap alignItems='flexEnd' gutterSize='m'>
          <EuiFlexItem>
            <MaterialTypeSelect
              value={materialType}
              onChange={setMaterialType}
            />
          </EuiFlexItem>
          <EuiFlexItem grow={false}>
            <EuiButton fill hasAriaDisabled isLoading={isLoading} type='submit'>
              <FormattedMessage
                defaultMessage='Pesquisar'
                id='circulation.reservation.record.search_button'
              />
            </EuiButton>
          </EuiFlexItem>
        </EuiFlexGroup>
        <EuiSpacer size='m' />
        <EuiCheckbox
          checked={reservedOnly}
          id={reservedOnlyId}
          label={formatMessage({
            defaultMessage: 'Listar apenas registros reservados',
            id: 'circulation.reservation.record.reserved_only',
          })}
          onChange={(event) => setReservedOnly(event.target.checked)}
        />
      </EuiForm>

      <EuiScreenReaderLive>
        {isLoading ? null : <ResultSummary recordSearch={recordSearch} />}
      </EuiScreenReaderLive>

      {result.status === 'failed' && (
        <Fragment>
          <EuiSpacer size='m' />
          <EuiCallOut
            announceOnMount
            color='danger'
            iconType='error'
            title={formatMessage({
              defaultMessage: 'Não foi possível pesquisar os registros',
              id: 'circulation.reservation.record.search_failed',
            })}
          />
        </Fragment>
      )}
      {result.status === 'empty' && (
        <Fragment>
          <EuiSpacer size='m' />
          <EuiText color='subdued' size='s'>
            <ResultSummary recordSearch={recordSearch} />
          </EuiText>
        </Fragment>
      )}
      {result.status === 'found' && (
        <Fragment>
          <EuiSpacer size='m' />
          <RecordResults
            recordSearch={recordSearch}
            response={result.response}
            {...reserveProps}
          />
        </Fragment>
      )}
    </EuiPanel>
  )
}

/** One line on what the search found; shown and announced. */
const ResultSummary: FC<{ recordSearch: RecordSearchState }> = ({
  recordSearch: { result },
}) => {
  if (result.status === 'empty') {
    return (
      <p>
        {result.message || (
          <FormattedMessage
            defaultMessage='Nenhum registro encontrado'
            id='circulation.reservation.record.no_results'
          />
        )}
      </p>
    )
  }

  if (result.status !== 'found') {
    return null
  }

  const { search } = result.response

  return (
    <p>
      <FormattedMessage
        defaultMessage='{count, plural, one {# registro encontrado} other {# registros encontrados}}, página {page} de {pageCount}'
        id='circulation.reservation.record.result_count'
        values={{
          count: search.record_count,
          page: search.page,
          pageCount: Math.max(search.page_count, 1),
        }}
      />
    </p>
  )
}

const RecordResults: FC<
  Props & { response: SuccessfulReservationRecordSearchResponse }
> = ({
  recordSearch,
  response,
  blockReason,
  audience,
  isReserving,
  onReserve,
}) => {
  const { formatMessage } = useIntl()
  const blockReasonId = useGeneratedHtmlId()
  const summaryRef = useRef<HTMLDivElement>(null)
  const { search } = response

  return (
    <Fragment>
      <div ref={summaryRef} tabIndex={-1}>
        <EuiText size='s'>
          <ResultSummary recordSearch={recordSearch} />
        </EuiText>
      </div>
      {search.record_count > search.record_limit && (
        <EuiText color='subdued' size='s'>
          <p>
            <FormattedMessage
              defaultMessage='Apenas os {limit, number} primeiros registros são exibidos.'
              id='circulation.reservation.record.limit'
              values={{ limit: search.record_limit }}
            />
          </p>
        </EuiText>
      )}
      <EuiSpacer size='s' />
      <ResultControls recordSearch={recordSearch} response={response} />
      {blockReason && (
        <Fragment>
          <EuiCallOut
            announceOnMount
            color={blockReason === 'no_reader' ? 'primary' : 'warning'}
            id={blockReasonId}
            size='s'
            title={
              <BlockReasonMessage audience={audience} reason={blockReason} />
            }
          />
          <EuiSpacer size='s' />
        </Fragment>
      )}
      <ul css={listStyles}>
        {search.data.map((record) => (
          <li key={record.id}>
            <RecordCard
              blockReasonId={blockReason ? blockReasonId : undefined}
              isReserving={isReserving}
              record={record}
              onReserve={onReserve}
            />
          </li>
        ))}
      </ul>
      {search.page_count > 1 && (
        <Fragment>
          <EuiSpacer size='m' />
          <EuiFlexGroup justifyContent='center'>
            <EuiPagination
              activePage={search.page - 1}
              aria-label={formatMessage({
                defaultMessage: 'Páginas de registros',
                id: 'circulation.reservation.record.pagination',
              })}
              pageCount={search.page_count}
              onPageClick={(index) => {
                // The button of the current page is disabled and would drop
                // the focus, so it goes back to the top of the results.
                summaryRef.current?.focus()
                void recordSearch.goToPage(index + 1)
              }}
            />
          </EuiFlexGroup>
        </Fragment>
      )}
    </Fragment>
  )
}

/** Sorts the results and narrows them to the field the terms were found in. */
const ResultControls: FC<{
  recordSearch: RecordSearchState
  response: SuccessfulReservationRecordSearchResponse
}> = ({ recordSearch: { view, sortBy, filterByGroup }, response }) => {
  const { formatMessage, formatNumber } = useIntl()
  const { getLegacyBibliographicIndexingGroupTranslation } =
    useLegacyTranslator()
  const groups = response.indexing_groups ?? []
  const groupCounts = response.search.indexing_group_count ?? []
  const defaultSort = groups.find(({ default_sort }) => default_sort)?.id

  const getGroupLabel = (groupId: number) => {
    if (groupId === 0) {
      return getLegacyBibliographicIndexingGroupTranslation('total')
    }

    const group = groups.find(({ id }) => id === groupId)

    return group
      ? getLegacyBibliographicIndexingGroupTranslation(group.translation_key)
      : String(groupId)
  }

  return (
    <Fragment>
      <EuiFlexGroup wrap gutterSize='m'>
        {groupCounts.length > 1 && (
          <EuiFlexItem>
            <EuiFormRow
              fullWidth
              label={formatMessage({
                defaultMessage: 'Encontrados em',
                id: 'circulation.reservation.record.group',
              })}
            >
              <EuiSelect
                compressed
                fullWidth
                options={groupCounts.map(({ group_id, result_count }) => ({
                  value: group_id,
                  text: `${getGroupLabel(group_id)} (${formatNumber(result_count)})`,
                }))}
                value={view?.indexingGroup ?? 0}
                onChange={(event) =>
                  void filterByGroup(Number(event.target.value))
                }
              />
            </EuiFormRow>
          </EuiFlexItem>
        )}
        <EuiFlexItem>
          <EuiFormRow
            fullWidth
            label={formatMessage({
              defaultMessage: 'Ordenar por',
              id: 'circulation.reservation.record.sort',
            })}
          >
            <EuiSelect
              compressed
              fullWidth
              options={groups
                .filter(({ sortable }) => sortable)
                .map(({ id }) => ({ value: id, text: getGroupLabel(id) }))}
              value={view?.sort ?? defaultSort}
              onChange={(event) => void sortBy(Number(event.target.value))}
            />
          </EuiFormRow>
        </EuiFlexItem>
      </EuiFlexGroup>
      <EuiSpacer size='m' />
    </Fragment>
  )
}

const BlockReasonMessage: FC<{
  reason: ReserveBlockReason
  audience: ReserveProps['audience']
}> = ({ reason, audience }) => {
  if (reason === 'no_reader') {
    return (
      <FormattedMessage
        defaultMessage='Para reservar um registro você precisa, primeiramente, selecionar um leitor'
        id='circulation.reservation.blocked.no_reader'
      />
    )
  }

  if (reason === 'blocked_reader') {
    return audience === 'self' ? (
      <FormattedMessage
        defaultMessage='Seu cadastro está bloqueado ou inativo. Procure a biblioteca para voltar a reservar.'
        id='circulation.reservation.blocked.self'
      />
    ) : (
      <FormattedMessage
        defaultMessage='O leitor está bloqueado ou inativo e não pode reservar'
        id='circulation.reservation.blocked.reader'
      />
    )
  }

  return audience === 'self' ? (
    <FormattedMessage
      defaultMessage='Você atingiu o limite de reservas. Exclua uma reserva para fazer outra.'
      id='circulation.reservation.limit_reached.self'
    />
  ) : (
    <FormattedMessage
      defaultMessage='O leitor atingiu o limite de reservas'
      id='circulation.reservation.limit_reached.reader'
    />
  )
}

export default RecordSearch
