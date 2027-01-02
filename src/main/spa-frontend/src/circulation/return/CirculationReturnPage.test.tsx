import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as lendingApi from '../../api-helpers/lending'
import { deferred } from '../../test/deferred'
import { ToastProvider } from '../../toasts/ToastProvider'

import {
  closedBag,
  holdingFixture,
  openHoldingLendingBag,
} from './testFixtures'
import CirculationReturnPage from '.'

import type { HoldingLendingBag } from '../../api-helpers/circulation/response-types'
import type {
  LendingHoldingSearchResponse,
  LendingReturnImmediateResponse,
} from '../../api-helpers/lending/response-types'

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

const api = vi.mocked(lendingApi)

const withIds = (bag: HoldingLendingBag, id: number): HoldingLendingBag => ({
  ...bag,
  id,
  holding: holdingFixture({ id, accession_number: `T-${id}` }),
  lending: { ...bag.lending!, id: id * 10, holdingId: id },
})

const found = (...data: HoldingLendingBag[]): LendingHoldingSearchResponse => ({
  success: true,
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

const returned = (id: number): LendingReturnImmediateResponse => ({
  success: true,
  data: withIds(closedBag(), id),
  undo_window_seconds: 30,
})

const openBag = (id: number) => withIds(openHoldingLendingBag(), id)

const renderPage = () => {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <IntlProvider locale='pt-BR' messages={{}}>
        <ToastProvider>
          <CirculationReturnPage />
        </ToastProvider>
      </IntlProvider>
    </QueryClientProvider>,
  )

  return screen.getByRole('searchbox')
}

describe('CirculationReturnPage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    api.searchHoldingsForReturn.mockImplementation(({ query }) =>
      Promise.resolve(found(openBag(Number(query.replace('T-', ''))))),
    )
    api.returnLendingImmediate.mockImplementation((lendingId) =>
      Promise.resolve(returned(lendingId / 10)),
    )
  })

  // The keyboard goes wherever the focus is, as with a barcode reader.
  it('returns two holdings read in sequence without touching the field', async () => {
    const user = userEvent.setup()
    const field = renderPage()

    await user.keyboard('T-10{Enter}')
    await waitFor(() => expect(field).toHaveValue(''))
    expect(field).toHaveFocus()

    await user.keyboard('T-11{Enter}')
    await waitFor(() =>
      expect(api.returnLendingImmediate.mock.calls).toEqual([[100], [110]]),
    )
  })

  it('returns a holding read while the previous return is running', async () => {
    const first = deferred<LendingReturnImmediateResponse>()
    api.returnLendingImmediate.mockReturnValueOnce(first.promise)
    const user = userEvent.setup()
    const field = renderPage()

    await user.keyboard('T-10{Enter}')
    await waitFor(() =>
      expect(api.returnLendingImmediate).toHaveBeenCalledWith(100),
    )

    await user.keyboard('T-11{Enter}')
    expect(field).toHaveValue('T-11')
    expect(api.searchHoldingsForReturn).toHaveBeenCalledTimes(1)

    await act(async () => first.resolve(returned(10)))

    await waitFor(() =>
      expect(api.returnLendingImmediate.mock.calls).toEqual([[100], [110]]),
    )
    await waitFor(() => expect(field).toHaveValue(''))
    expect(field).toHaveFocus()
  })

  it('keeps a code still being typed when the previous return ends', async () => {
    const first = deferred<LendingReturnImmediateResponse>()
    api.returnLendingImmediate.mockReturnValueOnce(first.promise)
    const user = userEvent.setup()
    renderPage()

    await user.keyboard('T-10{Enter}')
    await waitFor(() => expect(api.returnLendingImmediate).toHaveBeenCalled())
    await user.keyboard('T-10')
    await act(async () => first.resolve(returned(10)))
    await screen.findByText('Devolução realizada')
    await user.keyboard('1{Enter}')

    await waitFor(() =>
      expect(api.returnLendingImmediate).toHaveBeenLastCalledWith(1010),
    )
  })

  it('searches once when Enter is pressed twice', async () => {
    const search = deferred<LendingHoldingSearchResponse>()
    api.searchHoldingsForReturn.mockReturnValueOnce(search.promise)
    const user = userEvent.setup()
    const field = renderPage()

    await user.keyboard('T-10{Enter}{Enter}')
    await act(async () => search.resolve(found(openBag(10))))

    await waitFor(() => expect(field).toHaveValue(''))
    expect(api.searchHoldingsForReturn).toHaveBeenCalledTimes(1)
    expect(api.returnLendingImmediate).toHaveBeenCalledTimes(1)
  })

  it('returns the next holding after a search that fails', async () => {
    const search = deferred<LendingHoldingSearchResponse>()
    api.searchHoldingsForReturn.mockReturnValueOnce(search.promise)
    const user = userEvent.setup()
    renderPage()

    await user.keyboard('T-10{Enter}T-11{Enter}')
    await act(async () =>
      search.resolve({
        ...found(),
        success: false,
        message: 'Nada encontrado',
        message_level: 'warning',
      }),
    )

    await waitFor(() =>
      expect(api.returnLendingImmediate.mock.calls).toEqual([[110]]),
    )
    await screen.findByText('Devolução realizada')
    // The success of T-11 must not hide which code failed.
    expect(screen.getByText('Nada encontrado')).toBeInTheDocument()
    expect(screen.getByText('T-10')).toBeInTheDocument()
  })
  it('names the code whose request failed and goes on to the next', async () => {
    api.searchHoldingsForReturn.mockRejectedValueOnce(new Error('offline'))
    const user = userEvent.setup()
    renderPage()

    await user.keyboard('T-10{Enter}T-11{Enter}')

    expect(await screen.findByText('Falha na devolução')).toBeInTheDocument()
    expect(screen.getByText('T-10')).toBeInTheDocument()
    await waitFor(() =>
      expect(api.returnLendingImmediate.mock.calls).toEqual([[110]]),
    )
  })
})
