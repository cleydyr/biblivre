import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as holdingApi from '../../api-helpers/holding'
import { ToastProvider } from '../../toasts/ToastProvider'

import HoldingsPanel from './HoldingsPanel'

import type {
  Holding,
  OpenResult,
} from '../../api-helpers/search/response-types'

vi.mock('../../api-helpers/holding', () => ({
  listHoldings: vi.fn(),
  saveHolding: vi.fn(),
  convertHolding: vi.fn(),
  deleteHolding: vi.fn(),
  createAutomaticHoldings: vi.fn(),
}))

vi.mock('../../api-helpers/cataloging', () => ({
  validateBibliographicMarc: vi.fn().mockResolvedValue({
    success: true,
    diagnostics: [],
  }),
}))

const api = vi.mocked(holdingApi)

const record = {
  id: 42,
  title: 'Dom Casmurro',
  database: 'main',
  holdings_count: 2,
  holdings_available: 1,
  holdings_lent: 1,
  holdings_reserved: 0,
} as unknown as OpenResult

function holding(overrides: Partial<Holding>): Holding {
  return {
    id: 1,
    record_id: 42,
    accession_number: 'Bib.2026.1',
    availability: 'available',
    location_d: 'ex.1',
    marc: '949 __|aBib.2026.1',
    json: {
      '090': [{ a: ['869.3'], b: ['A474d'], c: ['v.1'], d: ['ex.1'] }],
      '949': [{ a: ['Bib.2026.1'] }],
    },
    ...overrides,
  } as Holding
}

function renderPanel() {
  const onEdit = vi.fn()

  render(
    <EuiProvider>
      <IntlProvider defaultLocale='pt-BR' locale='pt-BR'>
        <QueryClientProvider
          client={
            new QueryClient({ defaultOptions: { queries: { retry: false } } })
          }
        >
          <ToastProvider>
            <HoldingsPanel database='main' record={record} onEdit={onEdit} />
          </ToastProvider>
        </QueryClientProvider>
      </IntlProvider>
    </EuiProvider>,
  )

  return { onEdit }
}

describe('HoldingsPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    api.listHoldings.mockResolvedValue({ success: true, list: {} })
    api.saveHolding.mockResolvedValue({
      success: true,
      message: 'Registro incluído com sucesso',
      data: holding({}),
    })
  })

  it('lists the holdings with their availability and counts', async () => {
    api.listHoldings.mockResolvedValue({
      success: true,
      list: {
        data: [
          holding({}),
          holding({
            id: 2,
            accession_number: 'Bib.2026.2',
            availability: 'unavailable',
            json: {
              '090': [{ a: ['869.3'], b: ['A474d'], c: ['v.2'], d: ['ex.1'] }],
            },
          }),
        ],
      },
    })

    renderPanel()

    const table = await screen.findByRole('table')
    expect(within(table).getByText('Bib.2026.1')).toBeInTheDocument()
    expect(within(table).getByText('Indisponível')).toBeInTheDocument()
    expect(within(table).getByText('869.3 A474d v.2 ex.1')).toBeInTheDocument()
    expect(api.listHoldings).toHaveBeenCalledWith(42)
    // Generating is offered only before the record has holdings.
    expect(
      screen.queryByRole('button', { name: 'Gerar exemplares' }),
    ).not.toBeInTheDocument()
  })

  it('adds a holding from the form, with its availability', async () => {
    const { onEdit } = renderPanel()

    await userEvent.click(
      await screen.findByRole('button', { name: 'Novo exemplar' }),
    )
    await userEvent.type(
      screen.getByRole('textbox', { name: 'Classificação' }),
      '869.3',
    )
    await userEvent.selectOptions(
      screen.getByRole('combobox', { name: 'Disponibilidade' }),
      'unavailable',
    )
    await userEvent.click(
      screen.getByRole('button', { name: 'Salvar exemplar' }),
    )

    await waitFor(() => expect(api.saveHolding).toHaveBeenCalled())

    const payload = api.saveHolding.mock.calls[0][0]
    expect(payload).toMatchObject({
      id: 0,
      recordId: 42,
      from: 'form',
      availability: 'unavailable',
      database: 'main',
    })
    expect(JSON.parse(payload.data)['090'][0].a).toEqual(['869.3'])
    expect(onEdit).toHaveBeenLastCalledWith(false)
    // Saved: back to the list.
    expect(
      await screen.findByRole('button', { name: 'Novo exemplar' }),
    ).toBeInTheDocument()
  })

  it('edits a holding in place and saves it under its id', async () => {
    api.listHoldings.mockResolvedValue({
      success: true,
      list: { data: [holding({ id: 7 })] },
    })

    renderPanel()

    await userEvent.click(
      await screen.findByRole('button', {
        name: 'Editar o exemplar Bib.2026.1',
      }),
    )

    expect(
      screen.getByRole('textbox', { name: 'Tombo Patrimonial' }),
    ).toHaveValue('Bib.2026.1')

    await userEvent.click(
      screen.getByRole('button', { name: 'Salvar exemplar' }),
    )

    await waitFor(() =>
      expect(api.saveHolding).toHaveBeenCalledWith(
        expect.objectContaining({ id: 7, recordId: 42 }),
      ),
    )
  })

  it('deletes a holding for good after confirmation', async () => {
    api.listHoldings.mockResolvedValue({
      success: true,
      list: { data: [holding({ id: 7 })] },
    })
    api.deleteHolding.mockResolvedValue({
      success: true,
      message: 'Registro excluído com sucesso',
    })

    renderPanel()

    await userEvent.click(
      await screen.findByRole('button', {
        name: 'Excluir o exemplar Bib.2026.1',
      }),
    )
    await userEvent.click(
      await screen.findByRole('button', { name: 'Excluir permanentemente' }),
    )

    await waitFor(() => expect(api.deleteHolding).toHaveBeenCalledWith(7))
    expect(
      await screen.findByText('Registro excluído com sucesso'),
    ).toBeInTheDocument()
  })

  it('generates copies of every volume at once', async () => {
    api.createAutomaticHoldings.mockResolvedValue({
      success: true,
      list: { data: Array.from({ length: 6 }, (_, id) => holding({ id })) },
    })

    renderPanel()

    await userEvent.click(
      await screen.findByRole('button', { name: 'Gerar exemplares' }),
    )

    const copies = screen.getByRole('spinbutton', {
      name: 'Exemplares de cada volume',
    })
    await userEvent.clear(copies)
    await userEvent.type(copies, '2')
    await userEvent.click(
      screen.getByRole('radio', { name: 'Todos os volumes, do 1 ao último' }),
    )
    await userEvent.type(
      screen.getByRole('spinbutton', { name: 'Quantidade de volumes' }),
      '3',
    )
    await userEvent.type(
      screen.getByRole('textbox', { name: 'Tipo de aquisição' }),
      'Doação',
    )
    await userEvent.click(
      screen.getByRole('button', { name: 'Gerar 6 exemplares' }),
    )

    await waitFor(() =>
      expect(api.createAutomaticHoldings).toHaveBeenCalledWith({
        recordId: 42,
        database: 'main',
        holdingCount: 2,
        volumeCount: 3,
        library: '',
        acquisitionType: 'Doação',
        acquisitionDate: '',
      }),
    )
    expect(await screen.findByText('6 exemplares gerados')).toBeInTheDocument()
  })

  it('asks for a volume when one was chosen but not given', async () => {
    renderPanel()

    await userEvent.click(
      await screen.findByRole('button', { name: 'Gerar exemplares' }),
    )
    await userEvent.click(
      screen.getByRole('radio', { name: 'Um volume específico da obra' }),
    )
    await userEvent.click(
      screen.getByRole('button', { name: 'Gerar 1 exemplar' }),
    )

    expect(
      await screen.findByText('Informe um número inteiro maior que zero.'),
    ).toBeInTheDocument()
    expect(api.createAutomaticHoldings).not.toHaveBeenCalled()
  })
})
