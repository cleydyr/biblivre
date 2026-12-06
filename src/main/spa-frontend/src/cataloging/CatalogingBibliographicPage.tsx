import { EuiButton, EuiFlexGroup, EuiPanel } from '@elastic/eui'
import { useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import PageTemplate from '../components/PageTemplate'
import BibliographicSearchControls from '../search/BibliographicSearchControls'
import BibliographicSearchResults from '../search/BibliographicSearchResults'
import { usePaginatedSearch } from '../search/hooks'

import RecordEditorFlyout from './editor/RecordEditorFlyout'
import DatabaseSelector from './DatabaseSelector'

import type { DefaultItemAction } from '@elastic/eui'

import type { RecordDatabase } from '../api-helpers/cataloging/types'
import type { BibliographicRecord } from '../api-helpers/search/response-types'
import type {
  BibliographicMaterial,
  EncodedQueryField,
  SearchMode,
  SearchQueryTerms,
} from '../api-helpers/search/types'

/** `recordId` undefined catalogues a new record. */
type EditorState = { recordId?: number } | null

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
      name: (
        <FormattedMessage
          defaultMessage='Editar'
          id='cataloging.bibliographic.actions.edit'
        />
      ),
      description: formatMessage({
        defaultMessage: 'Editar registro',
        id: 'cataloging.bibliographic.actions.edit.description',
      }),
      icon: 'pencil',
      type: 'icon',
      available: () => database !== 'trash',
      onClick: (record) => setEditor({ recordId: record.id }),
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
        <EuiPanel hasBorder paddingSize='l'>
          <EuiFlexGroup direction='column'>
            <DatabaseSelector
              value={database}
              onChange={(next) => {
                setDatabase(next)
                setPage(0)
                // Choosing a database lists it right away, keeping any terms.
                setQuerySubmittedOnce(true)
              }}
            />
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
          </EuiFlexGroup>
        </EuiPanel>
        <BibliographicSearchResults
          database={database}
          isSearchError={search.isError}
          isSearchFetching={search.isFetching}
          isSearchSuccess={search.isSuccess}
          materialType={materialType}
          recordActions={recordActions}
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
          database={database}
          recordId={editor.recordId}
          onClose={() => setEditor(null)}
          onSaved={() => setEditor(null)}
        />
      )}
    </PageTemplate>
  )
}

export default CatalogingBibliographicPage
