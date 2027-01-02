import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import * as circulationApi from '../../api-helpers/circulation'
import * as lendingApi from '../../api-helpers/lending'
import { deferred } from '../../test/deferred'
import { emitScan, resetScanner, scannerState } from '../../test/zxingMock'
import { ToastProvider } from '../../toasts/ToastProvider'
import {
  closedBag,
  holdingFixture,
  openHoldingLendingBag,
  unpaidFine,
} from '../return/testFixtures'

import CirculationLendingPage from '.'

import type { HoldingLendingBag } from '../../api-helpers/circulation/response-types'
import type {
  LendingHoldingSearchResponse,
  LendingReader,
  LendingUserSearchResponse,
} from '../../api-helpers/lending/response-types'

vi.mock('@zxing/browser', () => import('../../test/zxingMock'))

vi.mock('../../api-helpers/lending', () => ({
  searchReadersForLending: vi.fn(),
  searchHoldingsForReturn: vi.fn(),
  lendHolding: vi.fn(),
  renewLending: vi.fn(),
  returnLendingImmediate: vi.fn(),
  printLendingReceipt: vi.fn(),
  undoLendingReturn: vi.fn(),
  payLendingFine: vi.fn(),
  adjustLendingFine: vi.fn(),
}))

vi.mock('../../api-helpers/circulation', async (importOriginal) => ({
  ...(await importOriginal<typeof circulationApi>()),
  getCirculationUserTabData: vi.fn(),
}))

vi.mock('../../api-helpers/user-type/hooks', () => ({
  useUserType: (id: number | undefined) => ({
    data:
      id === undefined
        ? undefined
        : { id, name: 'Padrão', lendingLimit: 2, lendingTimeLimit: 7 },
  }),
}))

vi.mock('../../api-helpers/user-searchable-fields/hooks', () => ({
  useUserSearchableFields: () => ({ data: [{ key: 'email' }] }),
}))

const api = vi.mocked(lendingApi)
const tabData = vi.mocked(circulationApi.getCirculationUserTabData)

const paged = <T,>(data: T[]) => ({
  success: true as const,
  search: {
    id: 1,
    record_count: data.length,
    record_limit: 100,
    records_per_page: 25,
    page: 1,
    page_count: 1,
    time: 0,
    data,
  },
})

const readerRow = (): LendingReader => {
  const bag = openHoldingLendingBag()

  return {
    id: bag.user!.id,
    user: bag.user!,
    lendingInfo: [{ ...bag, user: undefined }],
  }
}

const otherReader = (id = 7, name = 'Maria'): LendingReader => ({
  id,
  user: { ...readerRow().user, id, name },
})

const availableBag = (id = 20, accession = `T-${id}`): HoldingLendingBag => ({
  ...openHoldingLendingBag(),
  id,
  holding: holdingFixture({ id, accession_number: accession }),
  biblio: { ...openHoldingLendingBag().biblio!, title: `Livro ${id}` },
  user: undefined,
  lending: undefined,
})

const lentBag = (bag: HoldingLendingBag, lendingId = 900) => ({
  ...bag,
  user: readerRow().user,
  lending: {
    ...openHoldingLendingBag().lending!,
    id: lendingId,
    holdingId: bag.holding.id,
    expectedReturnDate: openHoldingLendingBag().lending!.expectedReturnDate,
  },
})

const renderPage = () =>
  render(
    <QueryClientProvider
      client={
        new QueryClient({ defaultOptions: { queries: { retry: false } } })
      }
    >
      <IntlProvider locale='pt-BR' messages={{}}>
        <ToastProvider>
          <CirculationLendingPage />
        </ToastProvider>
      </IntlProvider>
    </QueryClientProvider>,
  )

const selectReader = async (user: ReturnType<typeof userEvent.setup>) => {
  await user.type(
    screen.getByRole('searchbox', { name: 'Buscar leitor' }),
    'joão{Enter}',
  )
  // A single match is opened without a click.
  await screen.findByRole('heading', { name: 'João', level: 3 })
}

const searchHoldings = async (
  user: ReturnType<typeof userEvent.setup>,
  query: string,
) => {
  await user.type(
    screen.getByRole('searchbox', { name: 'Buscar exemplar' }),
    `${query}{Enter}`,
  )
}

const holdingCard = async (title: string) => {
  const titleElement = await screen.findByText(title)
  const card = titleElement.closest('.euiPanel')

  if (!(card instanceof HTMLElement)) {
    throw new Error(`card for ${title} not found`)
  }

  return card
}

describe('CirculationLendingPage', () => {
  beforeEach(() => {
    resetScanner()
    api.searchReadersForLending.mockResolvedValue(
      paged([readerRow()]) as LendingUserSearchResponse,
    )
    tabData.mockResolvedValue({
      success: true,
      data: { data: [unpaidFine()] },
    } as Awaited<ReturnType<typeof circulationApi.getCirculationUserTabData>>)
  })

  afterEach(() => {
    vi.clearAllMocks()
  })

  it('searches readers on Enter and shows the selected reader', async () => {
    const user = userEvent.setup()
    renderPage()

    await selectReader(user)

    expect(api.searchReadersForLending).toHaveBeenCalledWith({
      query: 'joão',
      field: '',
      page: 1,
    })
    expect(
      screen.getByRole('heading', { name: 'João', level: 3 }),
    ).toBeInTheDocument()
    expect(screen.getByText('1 de 2')).toBeInTheDocument()
    expect(await screen.findByText(/2,50/)).toBeInTheDocument()
  })

  it('lends a holding and updates the reader lendings', async () => {
    const user = userEvent.setup()
    const bag = availableBag(20, 'T-20')
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([bag]) as LendingHoldingSearchResponse,
    )
    api.lendHolding.mockResolvedValue({
      success: true,
      message: 'Empréstimo realizado com sucesso',
      data: lentBag(bag),
    })
    renderPage()

    await selectReader(user)
    await searchHoldings(user, 'livro')
    await user.click(
      within(await holdingCard('Livro 20')).getByRole('button', {
        name: /^Emprestar/,
      }),
    )

    expect(api.lendHolding).toHaveBeenCalledWith({ holdingId: 20, userId: 3 })
    expect(
      await screen.findByText('Empréstimo realizado com sucesso'),
    ).toBeInTheDocument()
    expect(screen.getByText('2 de 2')).toBeInTheDocument()
    expect(
      screen.getByText('Limite de 2 empréstimos atingido'),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Imprimir recibo (1)' }),
    ).toBeEnabled()
  })

  it('shows the server refusal and keeps the holding available', async () => {
    const user = userEvent.setup()
    const bag = availableBag(20)
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([bag]) as LendingHoldingSearchResponse,
    )
    api.lendHolding.mockResolvedValue({
      success: false,
      message_level: 'warning',
      message: 'O exemplar não está disponível',
    })
    renderPage()

    await selectReader(user)
    await searchHoldings(user, 'livro')
    await user.click(
      within(await holdingCard('Livro 20')).getByRole('button', {
        name: /^Emprestar/,
      }),
    )

    expect(
      await screen.findByText('O exemplar não está disponível'),
    ).toBeInTheDocument()
    expect(screen.getByText('1 de 2')).toBeInTheDocument()
    expect(
      within(await holdingCard('Livro 20')).getByText('Disponível'),
    ).toBeInTheDocument()
  })

  it('lends right away when a scanned accession number matches one holding', async () => {
    const user = userEvent.setup()
    const bag = availableBag(21, 'T-21')
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([bag]) as LendingHoldingSearchResponse,
    )
    api.lendHolding.mockResolvedValue({ success: true, data: lentBag(bag) })
    renderPage()

    await selectReader(user)
    await searchHoldings(user, 'T-21')

    await waitFor(() => {
      expect(api.lendHolding).toHaveBeenCalledWith({
        holdingId: 21,
        userId: 3,
      })
    })
  })

  describe('while a scanned holding is being lent', () => {
    const bag = availableBag(21, 'T-21')

    const scanWithPendingLending = async (
      user: ReturnType<typeof userEvent.setup>,
    ) => {
      const lending = deferred<Awaited<ReturnType<typeof api.lendHolding>>>()
      api.searchHoldingsForReturn.mockResolvedValue(
        paged([bag]) as LendingHoldingSearchResponse,
      )
      api.lendHolding.mockReturnValue(lending.promise)
      renderPage()

      await selectReader(user)
      await searchHoldings(user, 'T-21')
      await waitFor(() => {
        expect(api.lendHolding).toHaveBeenCalled()
      })

      return async () => {
        lending.resolve({ success: true, data: lentBag(bag) })
        expect(
          await screen.findByText('Empréstimo realizado'),
        ).toBeInTheDocument()
      }
    }

    const holdingField = () =>
      screen.getByRole('searchbox', { name: 'Buscar exemplar' })

    it('sends a single request when Enter is pressed during the search', async () => {
      const user = userEvent.setup()
      const search = deferred<LendingHoldingSearchResponse>()
      api.searchHoldingsForReturn.mockReturnValue(search.promise)
      api.lendHolding.mockResolvedValue({ success: true, data: lentBag(bag) })
      renderPage()

      await selectReader(user)
      await searchHoldings(user, 'T-21{Enter}')
      search.resolve(paged([bag]) as LendingHoldingSearchResponse)

      await waitFor(() => {
        expect(holdingField()).toHaveValue('')
      })
      expect(api.searchHoldingsForReturn).toHaveBeenCalledTimes(1)
      expect(api.lendHolding).toHaveBeenCalledTimes(1)
    })

    it('sends a single request when the code is scanned again', async () => {
      const user = userEvent.setup()
      const finishLending = await scanWithPendingLending(user)
      await user.keyboard('{Enter}T-21{Enter}')
      await finishLending()

      expect(api.searchHoldingsForReturn).toHaveBeenCalledTimes(1)
      expect(api.lendHolding).toHaveBeenCalledTimes(1)
      expect(holdingField()).toHaveValue('')
      expect(screen.queryByText(/não foi pesquisado/)).not.toBeInTheDocument()
    })

    it.each(['T-22', 'T-21'])(
      'keeps the next code whole when %s is typed so far',
      async (typed) => {
        const user = userEvent.setup()
        const finishLending = await scanWithPendingLending(user)
        await user.keyboard(typed)
        await finishLending()
        await user.keyboard('5')

        expect(holdingField()).toHaveValue(`${typed}5`)
        expect(holdingField()).toHaveFocus()
      },
    )

    it('tells that the next code was not searched and lets Enter do it', async () => {
      const user = userEvent.setup()
      const finishLending = await scanWithPendingLending(user)
      await user.keyboard('T-22{Enter}')
      await finishLending()

      expect(
        screen.getAllByText(/^"T-22" não foi pesquisado/).length,
      ).toBeGreaterThan(0)
      expect(holdingField()).toHaveValue('T-22')
      expect(api.searchHoldingsForReturn).toHaveBeenCalledTimes(1)

      await user.keyboard('{Enter}')
      await waitFor(() => {
        expect(api.searchHoldingsForReturn).toHaveBeenLastCalledWith(
          expect.objectContaining({ query: 'T-22' }),
        )
      })
    })

    it('replaces a code that was not searched with the next scan', async () => {
      const user = userEvent.setup()
      const finishLending = await scanWithPendingLending(user)
      await user.keyboard('T-22{Enter}')
      await finishLending()
      await user.keyboard('T-23')

      expect(holdingField()).toHaveValue('T-23')
    })

    it('replaces it even when the next scan starts before the end', async () => {
      const user = userEvent.setup()
      const finishLending = await scanWithPendingLending(user)
      await user.keyboard('T-22{Enter}T-')
      await finishLending()
      await user.keyboard('23')

      expect(holdingField()).toHaveValue('T-23')
      expect(
        screen.getAllByText(/^"T-22" não foi pesquisado/).length,
      ).toBeGreaterThan(0)
    })

    it('replaces a repeated scan with the next code', async () => {
      const user = userEvent.setup()
      const finishLending = await scanWithPendingLending(user)
      await user.keyboard('T-21{Enter}T-22{Enter}')
      await finishLending()

      expect(holdingField()).toHaveValue('T-22')
    })

    it('does not report a repeated scan of a holding that is not lent', async () => {
      const user = userEvent.setup()
      const search = deferred<LendingHoldingSearchResponse>()
      api.searchHoldingsForReturn.mockReturnValue(search.promise)
      renderPage()

      await searchHoldings(user, 'T-21')
      await user.keyboard('T-21{Enter}')
      search.resolve(paged([lentBag(bag)]) as LendingHoldingSearchResponse)

      expect(await screen.findByText('Livro 21')).toBeInTheDocument()
      expect(screen.queryByText(/não foi pesquisado/)).not.toBeInTheDocument()
    })

    it('leaves the focus where staff moved it after an ignored scan', async () => {
      const user = userEvent.setup()
      const search = deferred<LendingHoldingSearchResponse>()
      api.searchHoldingsForReturn.mockReturnValue(search.promise)
      renderPage()

      await searchHoldings(user, 'T-21')
      await user.keyboard('T-22{Enter}')
      const readerField = screen.getByRole('searchbox', {
        name: 'Buscar leitor',
      })
      await user.click(readerField)
      search.resolve(paged([bag]) as LendingHoldingSearchResponse)

      expect(await screen.findByText('Livro 21')).toBeInTheDocument()
      expect(readerField).toHaveFocus()
    })
  })

  it('lets a search that lent nothing be refined', async () => {
    const user = userEvent.setup()
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([availableBag(20)]) as LendingHoldingSearchResponse,
    )
    renderPage()

    await searchHoldings(user, 'livro')
    await screen.findByText('Livro 20')
    await user.keyboard(' azul')

    expect(
      screen.getByRole('searchbox', { name: 'Buscar exemplar' }),
    ).toHaveValue('livro azul')
  })

  it('does not lend from the old results while a search is running', async () => {
    const user = userEvent.setup()
    api.searchHoldingsForReturn
      .mockResolvedValueOnce(
        paged([availableBag(20)]) as LendingHoldingSearchResponse,
      )
      .mockReturnValueOnce(new Promise(() => undefined))
    renderPage()

    await selectReader(user)
    await searchHoldings(user, 'livro')
    const lend = within(await holdingCard('Livro 20')).getByRole('button', {
      name: /^Emprestar/,
    })
    await searchHoldings(user, 'T-20')
    await waitFor(() => {
      expect(lend).toHaveAttribute('aria-disabled', 'true')
    })
    lend.focus()
    await user.keyboard('{Enter}')

    expect(api.lendHolding).not.toHaveBeenCalled()
  })

  it('searches again after a failed search', async () => {
    const user = userEvent.setup()
    api.searchHoldingsForReturn
      .mockResolvedValueOnce({
        success: false,
        message: 'Falha na pesquisa',
      } as LendingHoldingSearchResponse)
      .mockResolvedValueOnce(
        paged([availableBag(20)]) as LendingHoldingSearchResponse,
      )
    renderPage()

    await searchHoldings(user, 'livro')
    expect(
      (await screen.findAllByText('Falha na pesquisa')).length,
    ).toBeGreaterThan(0)
    await user.keyboard('{Enter}')

    expect(await screen.findByText('Livro 20')).toBeInTheDocument()
  })

  it('searches readers with a scanned, unpadded user card id', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(
      screen.getAllByRole('button', { name: 'Escanear código de barras' })[0],
    )
    await waitFor(() => {
      expect(scannerState.callback).not.toBeNull()
    })
    emitScan('0000000003')

    await waitFor(() => {
      expect(api.searchReadersForLending).toHaveBeenCalledWith({
        query: '3',
        field: '',
        page: 1,
      })
    })
    expect(
      await screen.findByRole('heading', { name: 'João', level: 3 }),
    ).toBeInTheDocument()
  })

  it('lends right away when a scanned holding label matches one holding', async () => {
    const user = userEvent.setup()
    const bag = availableBag(21, '123')
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([bag]) as LendingHoldingSearchResponse,
    )
    api.lendHolding.mockResolvedValue({ success: true, data: lentBag(bag) })
    renderPage()

    await selectReader(user)
    await user.click(
      screen.getByRole('button', { name: 'Escanear código de barras' }),
    )
    await waitFor(() => {
      expect(scannerState.callback).not.toBeNull()
    })
    emitScan('0000000123')

    await waitFor(() => {
      expect(api.lendHolding).toHaveBeenCalledWith({
        holdingId: 21,
        userId: 3,
      })
    })
    expect(api.searchHoldingsForReturn).toHaveBeenCalledWith(
      expect.objectContaining({ query: '123', page: 1 }),
    )
  })

  it('warns when every free copy is reserved for other readers', async () => {
    const user = userEvent.setup()
    const bag = availableBag(22, 'T-22')
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([
        {
          ...bag,
          biblio: {
            ...bag.biblio!,
            holdings_reserved: 1,
            holdings_available: 1,
          },
        },
      ]) as LendingHoldingSearchResponse,
    )
    renderPage()

    await selectReader(user)
    await searchHoldings(user, 'T-22')

    const card = await holdingCard('Livro 22')

    expect(
      within(card).getByText('Título reservado para outros leitores'),
    ).toBeInTheDocument()
    expect(within(card).getByText(/Há 1 reserva ativa/)).toBeInTheDocument()
    expect(
      within(card).getByRole('button', { name: /^Emprestar/ }),
    ).toBeEnabled()
    expect(api.lendHolding).not.toHaveBeenCalled()
  })

  it('does not warn the reader who reserved the title', async () => {
    const user = userEvent.setup()
    const bag = availableBag(23, 'T-23')
    api.searchReadersForLending.mockResolvedValue(
      paged([
        { ...readerRow(), reservedRecords: [bag.biblio!.id] },
      ]) as LendingUserSearchResponse,
    )
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([
        {
          ...bag,
          biblio: {
            ...bag.biblio!,
            holdings_reserved: 1,
            holdings_available: 1,
          },
        },
      ]) as LendingHoldingSearchResponse,
    )
    api.lendHolding.mockResolvedValue({ success: true, data: lentBag(bag) })
    renderPage()

    await selectReader(user)
    await searchHoldings(user, 'livro')

    expect(
      within(await holdingCard('Livro 23')).queryByText(
        'Título reservado para outros leitores',
      ),
    ).not.toBeInTheDocument()
  })

  it('prints the receipt with the session lendings', async () => {
    const user = userEvent.setup()
    const bag = availableBag(20, 'T-20')
    const printWindow = {
      document: { write: vi.fn(), close: vi.fn() },
      focus: vi.fn(),
      print: vi.fn(),
    }
    vi.spyOn(window, 'open').mockReturnValue(printWindow as unknown as Window)
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([bag]) as LendingHoldingSearchResponse,
    )
    api.lendHolding.mockResolvedValue({
      success: true,
      data: lentBag(bag, 901),
    })
    api.printLendingReceipt.mockResolvedValue({
      success: true,
      receipt: '<p>recibo</p>',
    })
    renderPage()

    await selectReader(user)
    await searchHoldings(user, 'T-20')
    await user.click(
      await screen.findByRole('button', { name: 'Imprimir recibo (1)' }),
    )

    expect(api.printLendingReceipt).toHaveBeenCalledWith([901])
    await waitFor(() => {
      expect(printWindow.print).toHaveBeenCalled()
    })
    expect(printWindow.document.write).toHaveBeenCalledWith('<p>recibo</p>')
  })

  it('disables renewal of late lendings', async () => {
    const user = userEvent.setup()
    const row = readerRow()
    api.searchReadersForLending.mockResolvedValue(
      paged([
        {
          ...row,
          lendingInfo: row.lendingInfo?.map((bag) => ({
            ...bag,
            lending: { ...bag.lending!, daysLate: 4 },
          })),
        },
      ]) as LendingUserSearchResponse,
    )
    renderPage()

    await selectReader(user)

    expect(screen.getByText('4 dias de atraso')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /^Renovar/ })).toHaveAttribute(
      'aria-disabled',
      'true',
    )
  })

  it('searches readers in the chosen field and shows its value', async () => {
    const user = userEvent.setup()
    const joao = readerRow()
    const maria = otherReader()
    joao.user.fields.email = 'joao@example.com'
    api.searchReadersForLending.mockResolvedValue(
      paged([joao, maria]) as LendingUserSearchResponse,
    )
    renderPage()

    await user.selectOptions(
      screen.getByRole('combobox', { name: 'Campo de busca' }),
      'email',
    )
    await user.type(
      screen.getByRole('searchbox', { name: 'Buscar leitor' }),
      'example',
    )
    await user.click(screen.getByRole('button', { name: 'Pesquisar' }))

    expect(api.searchReadersForLending).toHaveBeenCalledWith({
      query: 'example',
      field: 'email',
      page: 1,
    })
    expect(await screen.findByText(/joao@example\.com/)).toBeInTheDocument()

    await user.click(
      screen.getByRole('button', { name: 'Limpar busca de leitores' }),
    )
    expect(screen.queryByText(/joao@example\.com/)).not.toBeInTheDocument()
    expect(
      screen.getByRole('searchbox', { name: 'Buscar leitor' }),
    ).toHaveFocus()
  })

  it('steps between the readers of the search, across pages', async () => {
    const user = userEvent.setup()
    const firstPage = paged([readerRow(), otherReader()])
    firstPage.search.page_count = 2
    firstPage.search.record_count = 3
    firstPage.search.records_per_page = 2
    const secondPage = paged([otherReader(9, 'Pedro')])
    Object.assign(secondPage.search, {
      page: 2,
      page_count: 2,
      record_count: 3,
      records_per_page: 2,
    })
    api.searchReadersForLending
      .mockResolvedValueOnce(firstPage as LendingUserSearchResponse)
      .mockResolvedValueOnce(secondPage as LendingUserSearchResponse)
    renderPage()

    await user.click(screen.getAllByRole('button', { name: 'Listar todos' })[0])
    await user.click(
      await screen.findByRole('button', { name: 'Selecionar João' }),
    )
    expect(
      screen.getByRole('searchbox', { name: 'Buscar exemplar' }),
    ).toHaveFocus()
    expect(
      screen.getByRole('button', { name: 'Leitor anterior' }),
    ).toHaveAttribute('aria-disabled', 'true')

    const next = screen.getByRole('button', { name: 'Próximo leitor' })
    await user.click(next)
    expect(
      screen.getByRole('heading', { name: 'Maria', level: 3 }),
    ).toBeInTheDocument()
    expect(next).toHaveFocus()

    await user.click(next)
    expect(
      await screen.findByRole('heading', { name: 'Pedro', level: 3 }),
    ).toBeInTheDocument()
    expect(screen.getByText('3 de 3')).toBeInTheDocument()
    expect(next).toHaveAttribute('aria-disabled', 'true')
  })

  describe('stepping to a reader on the next page', () => {
    const openLastReaderOfPage = async (
      user: ReturnType<typeof userEvent.setup>,
    ) => {
      const firstPage = paged([readerRow()])
      Object.assign(firstPage.search, {
        page_count: 2,
        record_count: 2,
        records_per_page: 1,
      })
      api.searchReadersForLending.mockResolvedValueOnce(
        firstPage as LendingUserSearchResponse,
      )
      renderPage()

      await user.click(
        screen.getAllByRole('button', { name: 'Listar todos' })[0],
      )
      await user.click(
        await screen.findByRole('button', { name: 'Selecionar João' }),
      )
    }

    it('keeps the reader and the navigation when the page fails', async () => {
      const user = userEvent.setup()
      await openLastReaderOfPage(user)
      api.searchReadersForLending.mockResolvedValueOnce({
        success: false,
        message: 'Falha na pesquisa',
      } as LendingUserSearchResponse)

      const next = screen.getByRole('button', { name: 'Próximo leitor' })
      await user.click(next)

      expect(
        (await screen.findAllByText('Falha na pesquisa')).length,
      ).toBeGreaterThan(0)
      expect(
        screen.getByRole('heading', { name: 'João', level: 3 }),
      ).toBeInTheDocument()
      expect(
        screen.getByRole('button', { name: 'Próximo leitor' }),
      ).not.toHaveAttribute('aria-disabled', 'true')
      // The reader's position and the lending count read the same here.
      expect(screen.getAllByText('1 de 2')).toHaveLength(2)
    })

    it('ignores the page when the reader was cleared meanwhile', async () => {
      const user = userEvent.setup()
      await openLastReaderOfPage(user)
      const page = deferred<LendingUserSearchResponse>()
      api.searchReadersForLending.mockReturnValueOnce(page.promise)

      await user.click(screen.getByRole('button', { name: 'Próximo leitor' }))
      await user.click(screen.getByRole('button', { name: 'Trocar leitor' }))
      await act(async () => {
        page.resolve(paged([otherReader()]) as LendingUserSearchResponse)
        await page.promise
      })

      expect(
        await screen.findByRole('button', { name: 'Selecionar João' }),
      ).toBeInTheDocument()
      expect(
        screen.queryByRole('heading', { name: 'Maria', level: 3 }),
      ).not.toBeInTheDocument()
    })
  })

  it('blocks the last return actions while another return is running', async () => {
    const user = userEvent.setup()
    const other = lentBag(availableBag(21))
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([openHoldingLendingBag(), other]) as LendingHoldingSearchResponse,
    )
    api.returnLendingImmediate
      .mockResolvedValueOnce({
        success: true,
        data: { ...closedBag(), lendingFine: unpaidFine() },
        undo_window_seconds: 120,
        undo_available_until: Date.now() + 120_000,
      })
      .mockReturnValueOnce(new Promise(() => undefined))
    renderPage()

    await searchHoldings(user, 'livro')
    const first = await holdingCard('A Hora da Estrela')
    await user.click(within(first).getByRole('button', { name: /^Devolver/ }))
    await screen.findByRole('button', { name: 'Ajustar' })

    const second = await holdingCard('Livro 21')
    await user.click(within(second).getByRole('button', { name: /^Devolver/ }))

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Desfazer' })).toBeDisabled()
    })
    expect(screen.getByRole('button', { name: 'Ajustar' })).toBeDisabled()
  })

  it('returns a late lending without a reader and settles its fine', async () => {
    const user = userEvent.setup()
    const bag = openHoldingLendingBag()
    bag.lending = {
      ...bag.lending!,
      daysLate: 5,
      dailyFine: 0.5,
      estimatedFine: 2.5,
    }
    api.searchHoldingsForReturn.mockResolvedValue({
      ...paged([bag]),
      currency_symbol: 'R$',
    } as LendingHoldingSearchResponse)
    api.returnLendingImmediate.mockResolvedValue({
      success: true,
      data: { ...closedBag(), lendingFine: unpaidFine() },
      undo_window_seconds: 120,
      undo_available_until: Date.now() + 120_000,
    })
    api.adjustLendingFine.mockResolvedValue({ success: true })
    api.payLendingFine.mockResolvedValue({ success: true })
    renderPage()

    await searchHoldings(user, 'hora')
    const card = await holdingCard('A Hora da Estrela')
    expect(within(card).getByText('Emprestado')).toBeInTheDocument()
    expect(within(card).getByText('R$ 0,50')).toBeInTheDocument()
    await user.click(within(card).getByRole('button', { name: /^Devolver/ }))

    const title = await screen.findByRole('heading', {
      name: 'Última devolução',
    })
    expect(title).toHaveFocus()

    await user.click(screen.getByRole('button', { name: 'Ajustar' }))
    const value = screen.getByRole('textbox', { name: 'Novo valor da multa' })
    await user.clear(value)
    await user.type(value, '1,75')
    await user.click(screen.getByRole('button', { name: 'Salvar valor' }))
    expect(api.adjustLendingFine.mock.calls[0][0]).toEqual({
      fineId: 9,
      value: 1.75,
    })

    await waitFor(() => {
      expect(screen.getAllByText('Valor: R$ 1,75').length).toBeGreaterThan(0)
    })
    await user.click(screen.getAllByRole('button', { name: 'Pagar' }).at(-1)!)
    expect(api.payLendingFine).toHaveBeenCalledWith(9, false)
    await waitFor(() => {
      expect(
        screen.queryByRole('button', { name: 'Ajustar' }),
      ).not.toBeInTheDocument()
    })
  })

  it('puts the lending back when a return is undone', async () => {
    const user = userEvent.setup()
    api.returnLendingImmediate.mockResolvedValue({
      success: true,
      data: closedBag(),
      undo_window_seconds: 120,
      undo_available_until: Date.now() + 120_000,
    })
    api.undoLendingReturn.mockResolvedValue({
      success: true,
      data: openHoldingLendingBag(),
    })
    renderPage()

    await selectReader(user)
    await user.click(screen.getByRole('button', { name: /^Devolver/ }))
    expect(
      await screen.findByText('Nenhum empréstimo em aberto'),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Desfazer' }))

    expect(
      await screen.findByRole('button', { name: /^Devolver/ }),
    ).toBeInTheDocument()
    expect(api.undoLendingReturn).toHaveBeenCalledWith(55)
    expect(
      screen.getByRole('button', { name: 'Imprimir recibo (0)' }),
    ).toHaveAttribute('aria-disabled', 'true')
  })

  it('asks for a reader before lending', async () => {
    const user = userEvent.setup()
    api.searchHoldingsForReturn.mockResolvedValue(
      paged([availableBag(21, 'T-21')]) as LendingHoldingSearchResponse,
    )
    renderPage()

    await searchHoldings(user, 'T-21')

    const lend = await screen.findByRole('button', { name: /^Emprestar/ })
    expect(lend).toHaveAttribute('aria-disabled', 'true')
    lend.focus()
    await user.keyboard('{Enter}')
    expect(api.lendHolding).not.toHaveBeenCalled()

    // The results stay, so the holding can be lent once a reader is chosen.
    await selectReader(user)
    expect(
      screen.getByRole('button', { name: /^Emprestar/ }),
    ).not.toHaveAttribute('aria-disabled', 'true')
  })
})
