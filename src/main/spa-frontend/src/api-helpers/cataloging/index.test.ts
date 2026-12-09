import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  convertBibliographicRecord,
  countBibliographicRecords,
  deleteBibliographicRecord,
  moveBibliographicRecords,
  saveBibliographicRecord,
  validateBibliographicMarc,
} from '.'

function sentParams(fetchMock: ReturnType<typeof vi.fn>) {
  return Object.fromEntries(
    new URLSearchParams(String(fetchMock.mock.calls[0][1].body)),
  )
}

describe('bibliographic cataloguing endpoints', () => {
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

  const record = {
    id: 0,
    from: 'form',
    data: '{"245":[{"a":["Dom Casmurro"]}]}',
    materialType: 'book',
    database: 'work',
  } as const

  it('saves a record with the legacy parameter names', async () => {
    await saveBibliographicRecord(record)

    expect(sentParams(fetchMock)).toEqual({
      controller: 'json',
      module: 'cataloging.bibliographic',
      action: 'save',
      id: '0',
      from: 'form',
      data: record.data,
      material_type: 'book',
      database: 'work',
    })
  })

  it('converts a record without saving it', async () => {
    await convertBibliographicRecord({ ...record, id: 12, from: 'marc' })

    expect(sentParams(fetchMock)).toMatchObject({
      action: 'convert',
      id: '12',
      from: 'marc',
    })
  })

  it('validates MARC text without converting or saving it', async () => {
    await validateBibliographicMarc('245 10|aDom Casmurro')

    expect(sentParams(fetchMock)).toMatchObject({
      module: 'cataloging.bibliographic',
      action: 'validate',
      data: '245 10|aDom Casmurro',
    })
  })

  it('deletes a record from the database it is in', async () => {
    await deleteBibliographicRecord(7, 'trash')

    expect(sentParams(fetchMock)).toMatchObject({
      action: 'delete',
      id: '7',
      database: 'trash',
    })
  })

  it('moves records as a comma-separated id list', async () => {
    await moveBibliographicRecords([1, 2, 3], 'private')

    expect(sentParams(fetchMock)).toMatchObject({
      action: 'move_records',
      id_list: '1,2,3',
      database: 'private',
    })
  })

  it('counts records of a database', async () => {
    await countBibliographicRecords('main')

    expect(sentParams(fetchMock)).toMatchObject({
      action: 'item_count',
      database: 'main',
    })
  })
})
