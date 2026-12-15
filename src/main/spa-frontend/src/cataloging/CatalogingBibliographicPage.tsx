import { EuiButton, EuiFlexGroup, EuiFlexItem, EuiPanel } from '@elastic/eui'
import { useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import PageTemplate from '../components/PageTemplate'
import BibliographicSearchControls from '../search/BibliographicSearchControls'
import BibliographicSearchResults from '../search/BibliographicSearchResults'
import { usePaginatedSearch } from '../search/hooks'

import RecordEditorFlyout from './editor/RecordEditorFlyout'
import DatabaseSelector from './DatabaseSelector'
import DeleteRecordModal from './DeleteRecordModal'
import { NoRecordsPrompt, StartPrompt } from './EmptyStates'
import MoveRecordsButton from './MoveRecordsButton'

import type { DefaultItemAction } from '@elastic/eui'

import type { RecordDatabase } from '../api-helpers/cataloging/types'
import type { BibliographicRecord } from '../api-helpers/search/response-types'
import type {
  BibliographicMaterial,
  EncodedQueryField,
  SearchMode,
  SearchQueryTerms,
} from '../api-helpers/search/types'

import type { RecordEditorView } from './editor/RecordEditorFlyout'

/** `recordId` undefined catalogues a new record. */
type EditorState = { recordId?: number; view?: RecordEditorView } | null

const CatalogingBibliographicPage = () => {
  const { formatMessage } = useIntl()

  const [database, setDatabase] = useState<RecordDatabase>('main')
  const [terms, setTerms] = useState<SearchQueryTerms | undefined>()
  const [page, setPage] = useState(0)
  const [sort, setSort] = useState<EncodedQueryField | undefined>(undefined)
  const [materialType, setMaterialType] = useState<BibliographicMaterial>('all')
  const [searchMode, setSearchMode] = useState<SearchMode>('simple')
  const [isQuerySubmittedOnce, setQuerySubmittedOnce] = useState(false)
  const [editor, setEditor] = useState<EditorState>(null)
  const [recordToDelete, setRecordToDelete] =
    useState<BibliographicRecord | null>(null)

  const search = usePaginatedSearch(
    terms,
    page,
    materialType,
    sort,
    searchMode,
    { enabled: isQuerySubmittedOnce },
    database,
  )

  const recordActions: Array<DefaultItemAction<BibliographicRecord>> = [
    {
      name: formatMessage({
        defaultMessage: 'Editar',
        id: 'cataloging.bibliographic.actions.edit',
      }),
      description: formatMessage({
        defaultMessage: 'Editar registro',
        id: 'cataloging.bibliographic.actions.edit.description',
      }),
      icon: 'pencil',
      type: 'icon',
      isPrimary: true,
      available: () => database !== 'trash',
      onClick: (record) => setEditor({ recordId: record.id }),
    },
    {
      name: formatMessage({
        defaultMessage: 'Exemplares',
        id: 'cataloging.bibliographic.actions.holdings',
      }),
      description: formatMessage({
        defaultMessage: 'Ver e cadastrar exemplares',
        id: 'cataloging.bibliographic.actions.holdings.description',
      }),
      icon: 'document',
      type: 'icon',
      available: () => database !== 'trash',
      onClick: (record) => setEditor({ recordId: record.id, view: 'holdings' }),
    },
    {
      name: formatMessage({
        defaultMessage: 'Excluir',
        id: 'cataloging.bibliographic.actions.delete',
      }),
      description: formatMessage({
        defaultMessage: 'Excluir registro',
        id: 'cataloging.bibliographic.actions.delete.description',
      }),
      icon: 'trash',
      type: 'icon',
      color: 'danger',
      onClick: setRecordToDelete,
    },
  ]

  return (
    <PageTemplate
      pageTitle={
        <FormattedMessage
          defaultMessage='Catalogação Bibliográfica'
          id='cataloging.bibliographic.header'
        />
      }
      rightSideItems={[
        <EuiButton
          key='new'
          fill
          iconType='plusCircle'
          isDisabled={database === 'trash'}
          onClick={() => setEditor({})}
        >
          <FormattedMessage
            defaultMessage='Novo registro'
            id='cataloging.bibliographic.new'
          />
        </EuiButton>,
      ]}
    >
      <EuiFlexGroup direction='column'>
        {/* The database sets what the whole page works on (results, new
            records, moves), so it comes before the search, not inside it. */}
        <DatabaseSelector
          value={database}
          onChange={(next) => {
            setDatabase(next)
            setPage(0)
            // Choosing a database lists it right away, keeping any terms.
            setQuerySubmittedOnce(true)
          }}
        />
        <EuiPanel hasBorder paddingSize='l'>
          <BibliographicSearchControls
            isLoading={search.isFetching}
            onQuerySubmited={(queryMaterialType, newTerms, mode) => {
              setTerms(newTerms)
              setPage(0)
              setMaterialType(queryMaterialType)
              setSearchMode(mode)
              setQuerySubmittedOnce(true)
            }}
          />
        </EuiPanel>
        {!isQuerySubmittedOnce && (
          <StartPrompt
            database={database}
            onListAll={() => {
              setTerms(undefined)
              setPage(0)
              setSearchMode('list_all')
              setQuerySubmittedOnce(true)
            }}
            onNewRecord={() => setEditor({})}
          />
        )}
        <BibliographicSearchResults
          database={database}
          isSearchError={search.isError}
          isSearchFetching={search.isFetching}
          isSearchSuccess={search.isSuccess}
          materialType={materialType}
          noResultsPrompt={
            <NoRecordsPrompt
              database={database}
              // Choosing a database without terms lists it too.
              isListing={terms === undefined || searchMode === 'list_all'}
              onNewRecord={() => setEditor({})}
            />
          }
          recordActions={recordActions}
          renderSelectionActions={(selectedRecords, clearSelection) => (
            <EuiFlexItem grow={false}>
              <MoveRecordsButton
                database={database}
                selectedRecords={selectedRecords}
                onMoved={clearSelection}
              />
            </EuiFlexItem>
          )}
          searchMode={searchMode}
          searchResults={search.data}
          sort={sort}
          terms={terms}
          onPageChange={setPage}
          onSortChange={(newSort) => {
            setSort(newSort)
            setPage(0)
          }}
        />
      </EuiFlexGroup>
      {editor && (
        <RecordEditorFlyout
          // A new record reopens as saved, so the next step, adding its
          // holdings, is one click away; the key resets the editor for it.
          key={editor.recordId ?? 'new'}
          database={database}
          initialView={editor.view}
          recordId={editor.recordId}
          onClose={() => setEditor(null)}
          onSaved={(saved) =>
            setEditor(
              editor.recordId === undefined
                ? { recordId: saved.id, view: 'holdings' }
                : null,
            )
          }
        />
      )}
      {recordToDelete && (
        <DeleteRecordModal
          database={database}
          record={recordToDelete}
          onClose={() => setRecordToDelete(null)}
        />
      )}
    </PageTemplate>
  )
}

export default CatalogingBibliographicPage
