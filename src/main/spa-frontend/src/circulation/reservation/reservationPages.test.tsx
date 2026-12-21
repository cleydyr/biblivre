import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import * as reservationApi from '../../api-helpers/reservation'
import { ToastProvider } from '../../toasts/ToastProvider'
import { iso, openHoldingLendingBag } from '../return/testFixtures'

import UserReservationPage from './UserReservationPage'
import CirculationReservationPage from '.'

import type { ReactElement } from 'react'

import type { ReservationBag } from '../../api-helpers/circulation/response-types'
import type {
  ReservableRecord,
  ReservationReader,
} from '../../api-helpers/reservation/response-types'

vi.mock('../../api-helpers/reservation', () => ({
  searchReadersForReservation: vi.fn(),
  openOwnReservations: vi.fn(),
  searchRecordsForReservation: vi.fn(),
  paginateRecordsForReservation: vi.fn(),
  reserveRecordForReader: vi.fn(),
  reserveRecordForSelf: vi.fn(),
  deleteReservation: vi.fn(),
}))

vi.mock('../../api-helpers/user-type/hooks', () => ({
  useUserType: (id: number | undefined) => ({
    data: id === undefined ? undefined : { id, reservationLimit: 2 },
  }),
}))

vi.mock('../../api-helpers/user-searchable-fields/hooks', () => ({
  useUserSearchableFields: () => ({ data: [{ key: 'email' }] }),
}))

const api = vi.mocked(reservationApi)
const { biblio, user: readerUser } = openHoldingLendingBag()

const bag = (id: number): ReservationBag => ({
  createdBy: 1,
  modifiedBy: 1,
  created: iso('2026-01-01T10:00:00'),
  modified: iso('2026-01-01T10:00:00'),
  biblio: biblio!,
  reservation: {
    id,
    recordId: 1,
    userId: 3,
    expires: iso('2026-01-08T00:00:00'),
    createdBy: 1,
    modifiedBy: 1,
    created: iso('2026-01-01T10:00:00'),
    modified: iso('2026-01-01T10:00:00'),
  },
})

const reader = (
  reservations: ReservationBag[] = [],
  status: ReservationReader['user']['status'] = 'active',
): ReservationReader => ({
  id: 3,
  user: { ...readerUser!, status },
  reservationInfoList: reservations,
})

const paged = <T,>(data: T[], page = 1, pageCount = 1) => ({
  success: true as const,
  search: {
    id: 77,
    record_count: data.length * pageCount,
    record_limit: 100,
    records_per_page: 25,
    page,
    page_count: pageCount,
    time: 0,
    data,
  },
})

const record: ReservableRecord = biblio!

const renderPage = (page: ReactElement) =>
  render(
    <QueryClientProvider
      client={
        new QueryClient({ defaultOptions: { queries: { retry: false } } })
      }
    >
      <IntlProvider locale='pt-BR' messages={{}}>
        <ToastProvider>{page}</ToastProvider>
      </IntlProvider>
    </QueryClientProvider>,
  )

const searchRecords = async (user: ReturnType<typeof userEvent.setup>) => {
  await user.type(
    await screen.findByRole('searchbox', {
      name: 'Título, autor, assunto ou ISBN',
    }),
    'estrela{Enter}',
  )
}

const selectReader = async (user: ReturnType<typeof userEvent.setup>) => {
  await user.type(
    screen.getByRole('searchbox', { name: 'Pesquisar Leitor' }),
    'joão{Enter}',
  )
  await user.click(
    await screen.findByRole('button', { name: 'Selecionar João' }),
  )
}

const reserveButton = () =>
  screen.findByRole('button', { name: 'Reservar A Hora da Estrela' })

const cancelReservation = async (user: ReturnType<typeof userEvent.setup>) => {
  await user.click(
    await screen.findByRole('button', {
      name: 'Excluir reserva de A Hora da Estrela',
    }),
  )
  await user.click(
    within(await screen.findByRole('alertdialog')).getByRole('button', {
      name: 'Excluir reserva',
    }),
  )
}

beforeEach(() => {
  api.searchRecordsForReservation.mockResolvedValue(paged([record]))
  api.paginateRecordsForReservation.mockResolvedValue(paged([record]))
  api.searchReadersForReservation.mockResolvedValue(paged([reader()]))
  api.openOwnReservations.mockResolvedValue({ success: true, data: reader() })
  api.deleteReservation.mockResolvedValue({ success: true })
})

afterEach(() => {
  vi.resetAllMocks()
})

describe('CirculationReservationPage', () => {
  it('asks for a reader before a record can be reserved', async () => {
    const user = userEvent.setup({ pointerEventsCheck: 0 })
    renderPage(<CirculationReservationPage />)

    await searchRecords(user)
    const button = await reserveButton()
    await user.click(button)

    expect(button).toHaveAttribute('aria-disabled', 'true')
    expect(button).toHaveAccessibleDescription(/selecionar um leitor/)
    expect(api.reserveRecordForReader).not.toHaveBeenCalled()
    expect(api.reserveRecordForSelf).not.toHaveBeenCalled()
  })

  it('reserves for the selected reader and moves focus to their name', async () => {
    const user = userEvent.setup()
    api.reserveRecordForReader.mockResolvedValue({
      success: true,
      data: bag(9),
    })
    renderPage(<CirculationReservationPage />)

    await selectReader(user)
    expect(screen.getByRole('heading', { name: 'João' })).toHaveFocus()

    await searchRecords(user)
    api.searchReadersForReservation.mockResolvedValue(paged([reader([bag(9)])]))
    await user.click(await reserveButton())

    expect(api.reserveRecordForReader).toHaveBeenCalledWith({
      recordId: 1,
      userId: 3,
    })
    expect(
      await screen.findByRole('heading', {
        name: 'Registros reservados: 1 de 2',
      }),
    ).toBeInTheDocument()
  })

  it('shows who reserved a record', async () => {
    const user = userEvent.setup()
    api.searchRecordsForReservation.mockResolvedValue(
      paged([
        { ...record, reservationInfo: [{ ...bag(9), user: readerUser }] },
      ]),
    )
    renderPage(<CirculationReservationPage />)

    await searchRecords(user)

    expect(
      await screen.findByText(/João \(matrícula 00003, Padrão\)/),
    ).toBeInTheDocument()
  })

  it('does not reserve for a blocked reader', async () => {
    const user = userEvent.setup()
    api.searchReadersForReservation.mockResolvedValue(
      paged([reader([], 'blocked')]),
    )
    renderPage(<CirculationReservationPage />)

    await selectReader(user)
    await searchRecords(user)

    expect(await reserveButton()).toHaveAccessibleDescription(/bloqueado/)
  })
})

describe('UserReservationPage', () => {
  it('reserves for the signed-in reader', async () => {
    const user = userEvent.setup()
    api.reserveRecordForSelf.mockResolvedValue({ success: true, data: bag(9) })
    renderPage(<UserReservationPage />)

    await searchRecords(user)
    await user.click(await reserveButton())

    expect(api.reserveRecordForSelf).toHaveBeenCalledWith(1)
    expect(api.searchRecordsForReservation).toHaveBeenCalledWith('self', {
      query: 'estrela',
      materialType: 'all',
      reservedOnly: false,
    })
  })

  it('shows the reason when the server refuses', async () => {
    const user = userEvent.setup()
    api.reserveRecordForSelf.mockResolvedValue({
      success: false,
      message_level: 'warning',
      message: 'Motivo da recusa',
    })
    renderPage(<UserReservationPage />)

    await searchRecords(user)
    await user.click(await reserveButton())

    expect(await screen.findByText('Motivo da recusa')).toBeInTheDocument()
  })

  it('cancels after confirmation and moves focus to the list heading', async () => {
    const user = userEvent.setup()
    api.openOwnReservations.mockResolvedValueOnce({
      success: true,
      data: reader([bag(9)]),
    })
    renderPage(<UserReservationPage />)

    await cancelReservation(user)

    expect(api.deleteReservation).toHaveBeenCalledWith('self', 9)
    const heading = await screen.findByRole('heading', {
      name: 'Registros reservados: 0 de 2',
    })
    await waitFor(() => {
      expect(heading).toHaveFocus()
    })
  })

  it('explains that the reservation limit was reached', async () => {
    const user = userEvent.setup()
    api.openOwnReservations.mockResolvedValue({
      success: true,
      data: reader([bag(9), bag(10)]),
    })
    renderPage(<UserReservationPage />)

    await searchRecords(user)

    expect(await reserveButton()).toHaveAccessibleDescription(/limite/)
  })

  it('tells a login without a reader that it cannot reserve', async () => {
    api.openOwnReservations.mockResolvedValue({
      success: false,
      message_level: 'warning',
      message: '',
    })
    renderPage(<UserReservationPage />)

    expect(
      await screen.findByText(/Este login não pertence a um leitor/),
    ).toBeInTheDocument()
  })

  it('pages the results and keeps the focus on them', async () => {
    const user = userEvent.setup()
    api.searchRecordsForReservation.mockResolvedValue(paged([record], 1, 2))
    api.paginateRecordsForReservation.mockResolvedValue(paged([record], 2, 2))
    renderPage(<UserReservationPage />)

    await searchRecords(user)
    await reserveButton()
    await user.click(screen.getByRole('button', { name: /2 of 2|2 de 2/ }))

    expect(api.paginateRecordsForReservation).toHaveBeenCalledWith(
      'self',
      expect.objectContaining({ searchId: 77, page: 2 }),
    )
    expect(document.activeElement).toHaveTextContent(/página 2 de 2/)
  })
})
