import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  convertHolding,
  createAutomaticHoldings,
  deleteHolding,
  listHoldings,
  saveHolding,
} from '.'

function sentParams(fetchMock: ReturnType<typeof vi.fn>) {
  return Object.fromEntries(
    new URLSearchParams(String(fetchMock.mock.calls[0][1].body)),
  )
}

describe('holding cataloguing endpoints', () => {
  let fetchMock: ReturnType<typeof vi.fn>

  beforeEach(() => {
    fetchMock = vi.fn().mockResolvedValue({
      status: 200,
      json: async () => ({ success: true }),
    })
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  const holding = {
    id: 0,
    recordId: 42,
    from: 'form',
    data: '{"090":[{"a":["869.3"]}]}',
    availability: 'available',
    database: 'main',
  } as const

  it('lists the holdings of a record', async () => {
    await listHoldings(42)

    expect(sentParams(fetchMock)).toEqual({
      controller: 'json',
      module: 'cataloging.holding',
      action: 'list',
      record_id: '42',
    })
  })

  it('saves a holding with the legacy parameter names', async () => {
    await saveHolding(holding)

    expect(sentParams(fetchMock)).toEqual({
      controller: 'json',
      module: 'cataloging.holding',
      action: 'save',
      id: '0',
      record_id: '42',
      from: 'form',
      data: holding.data,
      availability: 'available',
      material_type: 'holdings',
      database: 'main',
    })
  })

  it('converts a holding without saving it', async () => {
    await convertHolding({ ...holding, id: 7, from: 'marc' })

    expect(sentParams(fetchMock)).toMatchObject({
      action: 'convert',
      id: '7',
      from: 'marc',
      material_type: 'holdings',
    })
  })

  it('deletes a holding by id', async () => {
    await deleteHolding(7)

    expect(sentParams(fetchMock)).toEqual({
      controller: 'json',
      module: 'cataloging.holding',
      action: 'delete',
      id: '7',
    })
  })

  it('generates holdings, sending only the chosen volume option', async () => {
    await createAutomaticHoldings({
      recordId: 42,
      database: 'main',
      holdingCount: 2,
      volumeCount: 3,
      library: 'Central',
      acquisitionType: 'Doação',
      acquisitionDate: '01/12/2026',
    })

    const params = sentParams(fetchMock)

    expect(params).toEqual({
      controller: 'json',
      module: 'cataloging.holding',
      action: 'create_automatic_holding',
      record_id: '42',
      database: 'main',
      holding_count: '2',
      holding_volume_count: '3',
      holding_library: 'Central',
      holding_acquisition_type: 'Doação',
      holding_acquisition_date: '01/12/2026',
    })
    expect(params).not.toHaveProperty('holding_volume_number')
  })
})
