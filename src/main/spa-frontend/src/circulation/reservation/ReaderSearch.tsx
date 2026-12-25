import {
  EuiBasicTable,
  EuiButton,
  EuiCallOut,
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
} from '@elastic/eui'
import { Fragment, useEffect, useRef, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useReservationReaderSearchMutation } from '../../api-helpers/reservation/hooks'
import { useUserSearchableFields } from '../../api-helpers/user-searchable-fields/hooks'
import BarcodeScannerButton from '../../components/BarcodeScannerButton'
import { useLegacyTranslator } from '../../legacy_translations/context'
import { UserStatusBadge } from '../UserBadges'

import type { EuiBasicTableColumn } from '@elastic/eui'
import type { FC } from 'react'

import type {
  ReservationReader,
  ReservationReaderSearchResponse,
} from '../../api-helpers/reservation/response-types'
import type { ReservationReaderSearchPayload } from '../../api-helpers/reservation/types'

type Props = {
  /** Set when the search replaces a selected reader, whose button had focus. */
  focusOnMount: boolean
  onSelect: (reader: ReservationReader) => void
}

const ReaderSearch: FC<Props> = ({ focusOnMount, onSelect }) => {
  const { formatMessage } = useIntl()
  const translator = useLegacyTranslator()
  const inputRef = useRef<HTMLInputElement | null>(null)
  const [query, setQuery] = useState('')
  const [field, setField] = useState('')
  const resultsRef = useRef<HTMLElement>(null)
  // Kept while others load, so the pagination does not lose the focus. The
  // payload is the one that found them, and paging keeps to it.
  const [results, setResults] = useState<{
    payload: ReservationReaderSearchPayload
    response: ReservationReaderSearchResponse
  }>()
  const response = results?.response
  const { isPending, isError, mutate } = useReservationReaderSearchMutation()
  const { data: searchableFields = [] } = useUserSearchableFields()

  useEffect(() => {
    if (focusOnMount) {
      inputRef.current?.focus()
    }
  }, [focusOnMount])

  const search = (payload: ReservationReaderSearchPayload) => {
    mutate(payload, {
      onSuccess: (newResponse) => {
        setResults({ payload, response: newResponse })
      },
    })
  }

  return (
    <EuiPanel hasBorder>
      <EuiForm
        aria-label={formatMessage({
          defaultMessage: 'Pesquisar Leitor',
          id: 'circulation.reservation.reader.search_label',
        })}
        component='form'
        role='search'
        onSubmit={(event) => {
          event.preventDefault()
          search({ query: query.trim(), field })
        }}
      >
        <EuiFormRow
          fullWidth
          helpText={
            <FormattedMessage
              defaultMessage='Deixe em branco para listar todos os leitores.'
              id='circulation.reservation.reader.search_hint'
            />
          }
          label={
            <FormattedMessage
              defaultMessage='Pesquisar Leitor'
              id='circulation.reservation.reader.search_label'
            />
          }
        >
          <EuiFieldSearch
            fullWidth
            inputRef={(input) => {
              inputRef.current = input
            }}
            isClearable={false}
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
        </EuiFormRow>
        <EuiSpacer size='m' />
        <EuiFlexGroup wrap alignItems='flexEnd' gutterSize='s'>
          <EuiFlexItem>
            <EuiFormRow
              fullWidth
              label={
                <FormattedMessage
                  defaultMessage='Campo'
                  id='circulation.reservation.reader.search_field'
                />
              }
            >
              <EuiSelect
                fullWidth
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
          <EuiFlexItem grow={false}>
            <BarcodeScannerButton
              onScan={(text) => {
                setQuery(text)
                search({ query: text.trim(), field })
              }}
            />
          </EuiFlexItem>
          <EuiFlexItem grow={false}>
            <EuiButton fill hasAriaDisabled isLoading={isPending} type='submit'>
              <FormattedMessage
                defaultMessage='Pesquisar'
                id='circulation.reservation.reader.search_button'
              />
            </EuiButton>
          </EuiFlexItem>
        </EuiFlexGroup>
      </EuiForm>

      <EuiScreenReaderLive>
        {response &&
          !isPending &&
          (response.success ? (
            <FormattedMessage
              defaultMessage='{count, plural, one {# leitor encontrado} other {# leitores encontrados}}'
              id='circulation.reservation.reader.result_count'
              values={{ count: response.search.record_count }}
            />
          ) : (
            response.message
          ))}
      </EuiScreenReaderLive>

      {isError && (
        <Fragment>
          <EuiSpacer size='m' />
          <EuiCallOut
            announceOnMount
            color='danger'
            iconType='error'
            title={formatMessage({
              defaultMessage: 'Não foi possível pesquisar os leitores',
              id: 'circulation.reservation.reader.search_failed',
            })}
          />
        </Fragment>
      )}

      {results && response && !isError && (
        <Fragment>
          <EuiSpacer size='m' />
          <section
            ref={resultsRef}
            aria-label={formatMessage({
              defaultMessage: 'Leitores encontrados',
              id: 'circulation.reservation.reader.results_caption',
            })}
            tabIndex={-1}
          >
            <ReaderResults
              isLoading={isPending}
              noItemsMessage={response.success ? undefined : response.message}
              readers={response.success ? response.search.data : []}
              onSelect={onSelect}
            />
          </section>
          {response.success && response.search.page_count > 1 && (
            <Fragment>
              <EuiSpacer size='m' />
              <EuiFlexGroup justifyContent='center'>
                <EuiPagination
                  activePage={response.search.page - 1}
                  aria-label={formatMessage({
                    defaultMessage: 'Páginas de leitores',
                    id: 'circulation.reservation.reader.pagination',
                  })}
                  pageCount={response.search.page_count}
                  onPageClick={(index) => {
                    // The button of the current page is disabled and would
                    // drop the focus.
                    resultsRef.current?.focus()
                    search({ ...results.payload, page: index + 1 })
                  }}
                />
              </EuiFlexGroup>
            </Fragment>
          )}
        </Fragment>
      )}
    </EuiPanel>
  )
}

const ReaderResults: FC<{
  readers: ReservationReader[]
  isLoading: boolean
  noItemsMessage: string | undefined
  onSelect: (reader: ReservationReader) => void
}> = ({ readers, isLoading, noItemsMessage, onSelect }) => {
  const { formatMessage } = useIntl()

  const columns: EuiBasicTableColumn<ReservationReader>[] = [
    {
      name: formatMessage({
        defaultMessage: 'Nome',
        id: 'circulation.reservation.reader.name',
      }),
      render: ({ user }: ReservationReader) => user.name,
    },
    {
      name: formatMessage({
        defaultMessage: 'Matrícula',
        id: 'circulation.reservation.reader.enrollment',
      }),
      render: ({ user }: ReservationReader) => user.enrollment || user.id,
    },
    {
      name: formatMessage({
        defaultMessage: 'Tipo',
        id: 'circulation.reservation.reader.type',
      }),
      render: ({ user }: ReservationReader) => user.type_name,
    },
    {
      name: formatMessage({
        defaultMessage: 'Situação',
        id: 'circulation.reservation.reader.status',
      }),
      render: ({ user }: ReservationReader) => (
        <UserStatusBadge status={user.status} />
      ),
    },
    {
      name: formatMessage({
        defaultMessage: 'Reservas',
        id: 'circulation.reservation.reader.reservation_count',
      }),
      render: ({ reservationInfoList }: ReservationReader) =>
        reservationInfoList?.length ?? 0,
    },
    {
      align: 'right',
      name: formatMessage({
        defaultMessage: 'Ações',
        id: 'circulation.reservation.reader.actions',
      }),
      render: (reader: ReservationReader) => (
        <EuiButton
          aria-label={formatMessage(
            {
              defaultMessage: 'Selecionar {name}',
              id: 'circulation.reservation.reader.select_label',
            },
            { name: reader.user.name },
          )}
          size='s'
          onClick={() => onSelect(reader)}
        >
          <FormattedMessage
            defaultMessage='Selecionar'
            id='circulation.reservation.reader.select'
          />
        </EuiButton>
      ),
    },
  ]

  return (
    <EuiBasicTable
      columns={columns}
      itemId={({ user }) => String(user.id)}
      items={readers}
      loading={isLoading}
      noItemsMessage={noItemsMessage}
      tableCaption={formatMessage({
        defaultMessage: 'Leitores encontrados',
        id: 'circulation.reservation.reader.results_caption',
      })}
    />
  )
}

export default ReaderSearch
