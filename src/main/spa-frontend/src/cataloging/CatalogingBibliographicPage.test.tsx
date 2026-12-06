import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as catalogingApi from '../api-helpers/cataloging'
import * as searchApi from '../api-helpers/search'
import { ToastProvider } from '../toasts/ToastProvider'

import CatalogingBibliographicPage from './CatalogingBibliographicPage'

import type {
  BibliographicRecord,
  OpenResult,
  SearchResponse,
} from '../api-helpers/search/response-types'

vi.mock('../api-helpers/cataloging', () => ({
  countBibliographicRecords: vi.fn(),
  saveBibliographicRecord: vi.fn(),
  convertBibliographicRecord: vi.fn(),
  deleteBibliographicRecord: vi.fn(),
  moveBibliographicRecords: vi.fn(),
}))

vi.mock('../api-helpers/search', () => ({
  getCatalographicSearchResults: vi.fn(),
  paginateCatalographicSearchResults: vi.fn(),
  openBibliographicRecord: vi.fn(),
}))

vi.mock('../config/features', () => ({
  SEARCH_EXCEL_EXPORT_FEATURE: 'search_excel_export',
  useFeatureFlag: () => false,
}))

const cataloging = vi.mocked(catalogingApi)
const search = vi.mocked(searchApi)

const record = {
  id: 42,
  title: 'Dom Casmurro',
  author: 'Machado de Assis',
  material_type: 'book',
  database: 'work',
  marc: '245 10|aDom Casmurro',
  json: { '245': [{ ind1: '1', ind2: '0', a: ['Dom Casmurro'] }] },
  holdings_count: 0,
} as unknown as BibliographicRecord & OpenResult

function searchResponse(
  records: BibliographicRecord[] = [record],
): SearchResponse {
  return {
    success: true,
    search: {
      id: 1,
      record_count: records.length,
      record_limit: 1000,
      records_per_page: 25,
      page: 1,
      page_count: 1,
      time: 0,
      data: records,
    },
    indexing_group_count: [],
    record_type: 'biblio',
  } as unknown as SearchResponse
}

function renderPage() {
  render(
    <EuiProvider>
      <IntlProvider defaultLocale='pt-BR' locale='pt-BR'>
        <QueryClientProvider
          client={
            new QueryClient({ defaultOptions: { queries: { retry: false } } })
          }
        >
          <ToastProvider>
            <CatalogingBibliographicPage />
          </ToastProvider>
        </QueryClientProvider>
      </IntlProvider>
    </EuiProvider>,
  )
}

describe('CatalogingBibliographicPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    cataloging.countBibliographicRecords.mockImplementation(
      async (database) => ({
        success: true,
        count: database === 'work' ? 3 : 10,
      }),
    )
    search.getCatalographicSearchResults.mockResolvedValue(searchResponse())
    search.openBibliographicRecord.mockResolvedValue({
      success: true,
      data: record,
    })
  })

  it('lists a database when it is chosen, showing record counts', async () => {
    renderPage()

    const work = await screen.findByRole('button', { name: /trabalho/i })
    await waitFor(() => expect(work).toHaveTextContent('3'))

    await userEvent.click(work)

    expect(await screen.findByText('Dom Casmurro')).toBeInTheDocument()
    expect(search.getCatalographicSearchResults).toHaveBeenLastCalledWith(
      'all',
      undefined,
      'simple',
      'work',
    )
  })

  it('opens the editor for a new record and for a listed record', async () => {
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: 'Novo registro' }))
    expect(
      await screen.findByText('Novo registro bibliográfico'),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))

    await userEvent.click(screen.getByRole('button', { name: /trabalho/i }))
    await userEvent.click(await screen.findByRole('button', { name: 'Editar' }))

    expect(await screen.findByText('Editar registro nº 42')).toBeInTheDocument()
  })

  it('does not catalogue new records into the trash', async () => {
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: /lixeira/i }))

    expect(screen.getByRole('button', { name: 'Novo registro' })).toBeDisabled()
  })
})
