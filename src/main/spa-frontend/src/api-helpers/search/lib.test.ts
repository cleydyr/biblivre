import { describe, expect, it } from 'vitest'

import { buildSearchParameters } from './lib'

describe('buildSearchParameters', () => {
  it('searches the main catalogue by default', () => {
    expect(
      JSON.parse(buildSearchParameters('book', undefined, undefined)),
    ).toEqual({
      database: 'main',
      material_type: 'book',
      search_mode: 'list_all',
    })
  })

  it('searches the given database', () => {
    expect(
      JSON.parse(
        buildSearchParameters('all', { query: 'machado' }, 'simple', 'work'),
      ),
    ).toEqual({
      database: 'work',
      material_type: 'all',
      search_mode: 'simple',
      search_terms: [{ query: 'machado' }],
    })
  })
})
