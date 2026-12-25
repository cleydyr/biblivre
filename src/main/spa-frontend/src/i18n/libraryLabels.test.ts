import { describe, expect, it } from 'vitest'

import { applyLibraryLabels } from './libraryLabels'

const literal = (value: string) => [{ type: 0, value }]

describe('applyLibraryLabels', () => {
  it('replaces only the labels the library has rewritten', () => {
    const messages = applyLibraryLabels(
      { 'common.save': 'Salvar', 'common.cancel': 'Cancelar' },
      {
        labels: { 'common.save': 'Gravar', 'common.cancel': 'Voltar' },
        customized: ['common.save'],
      },
    )

    expect(messages).toEqual({
      'common.save': literal('Gravar'),
      'common.cancel': 'Cancelar',
    })
  })

  it('finds the label under the key of the classic interface', () => {
    const messages = applyLibraryLabels(
      { 'app.sideNav.circulation': 'Circulação' },
      {
        labels: { 'menu.circulation': 'Balcão' },
        customized: ['menu.circulation'],
      },
    )

    expect(messages['app.sideNav.circulation']).toEqual(literal('Balcão'))
  })

  it('leaves messages with values alone', () => {
    const messages = applyLibraryLabels(
      { 'some.count': '{count} exemplares' },
      { labels: { 'some.count': 'Exemplares' }, customized: ['some.count'] },
    )

    expect(messages['some.count']).toBe('{count} exemplares')
  })

  it('does not rename available copies after the label for all copies', () => {
    const id = 'search.bibliographic.holdings_count'
    const messages = applyLibraryLabels(
      { [id]: 'Ex. disponíveis' },
      { labels: { [id]: 'Volumes' }, customized: [id] },
    )

    expect(messages[id]).toBe('Ex. disponíveis')
  })
})
