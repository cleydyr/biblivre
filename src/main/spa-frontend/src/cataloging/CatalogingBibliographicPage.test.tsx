import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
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

/** Clicks a row action, inline or from the collapsed "All actions" menu. */
async function clickRowAction(name: string) {
  await screen.findByText('Dom Casmurro')

  const inline = screen.queryByRole('button', { name })

  if (inline) {
    await userEvent.click(inline)

    return
  }

  await userEvent.click(screen.getByRole('button', { name: /all actions/i }))
  await userEvent.click(await screen.findByRole('menuitem', { name }))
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
    await clickRowAction('Editar')

    expect(await screen.findByText('Editar registro nº 42')).toBeInTheDocument()
  })

  it('does not catalogue new records into the trash', async () => {
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: /lixeira/i }))

    expect(screen.getByRole('button', { name: 'Novo registro' })).toBeDisabled()
  })

  it('moves a record to the trash after confirmation', async () => {
    cataloging.deleteBibliographicRecord.mockResolvedValue({
      success: true,
      message: 'Registro excluído com sucesso',
    })
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: /trabalho/i }))
    await clickRowAction('Excluir')

    expect(screen.getByText(/irá para a lixeira/i)).toBeInTheDocument()
    await userEvent.click(
      screen.getByRole('button', { name: 'Mover para a lixeira' }),
    )

    await waitFor(() =>
      expect(cataloging.deleteBibliographicRecord).toHaveBeenCalledWith(
        42,
        'work',
      ),
    )
    expect(
      await screen.findByText('Registro excluído com sucesso'),
    ).toBeInTheDocument()
  })

  it('warns that deleting from the trash is permanent', async () => {
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: /lixeira/i }))
    await clickRowAction('Excluir')

    expect(screen.getByText(/excluído permanentemente/i)).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Excluir permanentemente' }),
    ).toBeInTheDocument()
  })

  it('moves the selected records to another database', async () => {
    cataloging.moveBibliographicRecords.mockResolvedValue({
      success: true,
      message: 'Registros movidos com sucesso',
    })
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: /trabalho/i }))
    await screen.findByText('Dom Casmurro')
    await userEvent.click(screen.getAllByRole('checkbox')[1])

    await userEvent.click(
      screen.getByRole('button', { name: 'Mover 1 registro para…' }),
    )
    expect(await screen.findAllByRole('menuitem')).toHaveLength(3)
    await userEvent.click(
      await screen.findByRole('menuitem', { name: 'Principal' }),
    )
    expect(
      within(screen.getByRole('alertdialog')).getByText('Dom Casmurro'),
    ).toBeInTheDocument()
    await userEvent.click(
      screen.getByRole('button', { name: 'Mover para Principal' }),
    )

    await waitFor(() =>
      expect(cataloging.moveBibliographicRecords).toHaveBeenCalledWith(
        [42],
        'main',
      ),
    )
    expect(
      await screen.findByText('Registros movidos com sucesso'),
    ).toBeInTheDocument()
  })

  it('starts with a prompt that lists the database', async () => {
    renderPage()

    expect(
      screen.getByRole('heading', {
        name: 'Encontre ou catalogue um registro',
      }),
    ).toBeInTheDocument()

    const [startListAll] = screen.getAllByRole('button', {
      name: 'Listar todos',
    })
    await userEvent.click(startListAll)

    expect(await screen.findByText('Dom Casmurro')).toBeInTheDocument()
    expect(
      screen.queryByRole('heading', {
        name: 'Encontre ou catalogue um registro',
      }),
    ).not.toBeInTheDocument()
  })

  it('says the trash is empty when it has no records', async () => {
    search.getCatalographicSearchResults.mockResolvedValue({
      success: false,
    } as unknown as SearchResponse)
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: /lixeira/i }))

    expect(
      await screen.findByRole('heading', { name: 'A lixeira está vazia' }),
    ).toBeInTheDocument()
  })

  it('offers to catalogue a record when nothing is found', async () => {
    search.getCatalographicSearchResults.mockResolvedValue({
      success: false,
    } as unknown as SearchResponse)
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: /trabalho/i }))

    expect(
      await screen.findByRole('heading', {
        name: 'Nenhum registro encontrado na base Trabalho',
      }),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Catalogar um novo registro' }),
    ).toBeInTheDocument()
  })

  it('restores records from the trash', async () => {
    cataloging.moveBibliographicRecords.mockResolvedValue({ success: true })
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: /lixeira/i }))
    await screen.findByText('Dom Casmurro')
    await userEvent.click(screen.getAllByRole('checkbox')[1])
    await userEvent.click(
      screen.getByRole('button', { name: 'Restaurar 1 registro para…' }),
    )
    await userEvent.click(
      await screen.findByRole('menuitem', { name: 'Principal' }),
    )
    await userEvent.click(
      screen.getByRole('button', { name: 'Restaurar para Principal' }),
    )

    await waitFor(() =>
      expect(cataloging.moveBibliographicRecords).toHaveBeenCalledWith(
        [42],
        'main',
      ),
    )
  })
})
