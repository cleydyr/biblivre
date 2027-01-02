import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, screen } from '@testing-library/react'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as lendingApi from '../../api-helpers/lending'
import { deferred } from '../../test/deferred'
import { ToastProvider } from '../../toasts/ToastProvider'

import { closedBag, openHoldingLendingBag, unpaidFine } from './testFixtures'
import useLastReturn from './useLastReturn'

import type { ReactNode } from 'react'

import type { LastReturnState } from './useLastReturn'

vi.mock('../../api-helpers/lending', () => ({
  undoLendingReturn: vi.fn(),
  payLendingFine: vi.fn(),
  adjustLendingFine: vi.fn(),
}))

const api = vi.mocked(lendingApi)

const wrapper = ({ children }: { children: ReactNode }) => (
  <QueryClientProvider client={new QueryClient()}>
    <IntlProvider locale='pt-BR' messages={{}}>
      <ToastProvider>{children}</ToastProvider>
    </IntlProvider>
  </QueryClientProvider>
)

const lateReturn = (lendingId: number, fineId: number): LastReturnState => {
  const bag = closedBag()

  return {
    holdingLendingBag: {
      ...bag,
      lending: { ...bag.lending!, id: lendingId },
      lendingFine: { ...unpaidFine(), id: fineId, lendingId },
    },
  }
}

const first = lateReturn(55, 9)
const second = lateReturn(56, 10)

describe('useLastReturn, when another return appears before the response', () => {
  const onUndone = vi.fn()

  beforeEach(() => {
    vi.clearAllMocks()
  })

  const renderWithFirstReturn = () => {
    const { result } = renderHook(() => useLastReturn({ onUndone }), {
      wrapper,
    })
    act(() => result.current.setLastReturn(first))

    return result
  }

  it('keeps the new return when the earlier one is undone', async () => {
    const response =
      deferred<Awaited<ReturnType<typeof lendingApi.undoLendingReturn>>>()
    api.undoLendingReturn.mockReturnValue(response.promise)
    const result = renderWithFirstReturn()
    const reopened = openHoldingLendingBag()

    await act(async () => {
      const undo = result.current.onUndo()
      result.current.setLastReturn(second)
      response.resolve({ success: true, data: reopened })
      await undo
    })

    expect(result.current.lastReturn).toEqual(second)
    expect(onUndone).toHaveBeenCalledWith(reopened)
  })

  it('leaves the new fine unpaid when the earlier one is paid', async () => {
    const response =
      deferred<Awaited<ReturnType<typeof lendingApi.payLendingFine>>>()
    api.payLendingFine.mockReturnValue(response.promise)
    const result = renderWithFirstReturn()

    await act(async () => {
      const payment = result.current.onPayFine(9)
      result.current.setLastReturn(second)
      response.resolve({ success: true })
      await payment
    })

    expect(result.current.lastReturn).toEqual(second)
  })

  it('leaves the new fine value when the earlier one is adjusted', async () => {
    const response =
      deferred<Awaited<ReturnType<typeof lendingApi.adjustLendingFine>>>()
    api.adjustLendingFine.mockReturnValue(response.promise)
    const result = renderWithFirstReturn()
    act(() => {
      result.current.setAdjustFineId(9)
      result.current.setAdjustValue('1')
    })

    await act(async () => {
      const adjustment = result.current.onAdjustFine()
      result.current.setLastReturn(second)
      response.resolve({ success: true })
      await adjustment
    })

    expect(result.current.lastReturn).toEqual(second)
  })
})

describe('useLastReturn, when a fine is adjusted', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    api.adjustLendingFine.mockResolvedValue({ success: true })
  })

  const adjustFineTo = async (value: string) => {
    const { result } = renderHook(() => useLastReturn({ onUndone: vi.fn() }), {
      wrapper,
    })
    act(() => {
      result.current.setLastReturn(first)
      result.current.setAdjustFineId(9)
      result.current.setAdjustValue(value)
    })
    await act(() => result.current.onAdjustFine())

    return result
  }

  it.each([
    ['empty', ''],
    ['only spaces', '   '],
  ])('rejects a value that is %s', async (_, value) => {
    const result = await adjustFineTo(value)

    expect(screen.getByText('Valor inválido')).toBeInTheDocument()
    expect(api.adjustLendingFine).not.toHaveBeenCalled()
    expect(result.current.lastReturn).toEqual(first)
    expect(result.current.adjustFineId).toBe(9)
  })

  it('accepts a typed zero', async () => {
    const result = await adjustFineTo('0')

    expect(api.adjustLendingFine).toHaveBeenCalledOnce()
    expect(api.adjustLendingFine.mock.calls[0][0]).toEqual({
      fineId: 9,
      value: 0,
    })
    expect(
      result.current.lastReturn?.holdingLendingBag.lendingFine?.value,
    ).toBe(0)
  })
})
