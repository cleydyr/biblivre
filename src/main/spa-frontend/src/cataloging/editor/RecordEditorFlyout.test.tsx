import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as catalogingApi from '../../api-helpers/cataloging'
import * as searchApi from '../../api-helpers/search'
import { ResponseError } from '../../generated-sources'
import { emitScan, resetScanner, scannerState } from '../../test/zxingMock'
import { ToastProvider } from '../../toasts/ToastProvider'

import RecordEditorFlyout from './RecordEditorFlyout'

import type { OpenResult } from '../../api-helpers/search/response-types'

import type { RecordEditorView } from './RecordEditorFlyout'

vi.mock('../../api-helpers/cataloging', () => ({
  saveBibliographicRecord: vi.fn(),
  convertBibliographicRecord: vi.fn(),
  validateBibliographicMarc: vi.fn(),
}))

vi.mock('../../api-helpers/holding', () => ({
  listHoldings: vi.fn().mockResolvedValue({ success: true, list: {} }),
}))

vi.mock('@zxing/browser', () => import('../../test/zxingMock'))

vi.mock('../../api-helpers/search', () => ({
  openBibliographicRecord: vi.fn(),
}))

const isbnLookup = vi.hoisted(() => ({
  enabled: false,
  lookupBook: vi.fn(),
}))

vi.mock('../../api-helpers/isbn-lookup/hooks', async () => {
  const { useMutation } = await import('@tanstack/react-query')

  return {
    useIsbnLookupEnabled: () => ({ data: isbnLookup.enabled }),
    useLookupBookByIsbnMutation: () =>
      useMutation({ mutationFn: isbnLookup.lookupBook }),
  }
})

const api = vi.mocked(catalogingApi)
const openRecord = vi.mocked(searchApi.openBibliographicRecord)

const existingRecord = {
  id: 42,
  title: 'Dom Casmurro',
  material_type: 'book',
  database: 'main',
  marc: '245 10|aDom Casmurro',
  json: { '245': [{ ind1: '1', ind2: '0', a: ['Dom Casmurro'] }] },
} as unknown as OpenResult

const refusedResponse = {
  success: false,
  message_level: 'warning',
  message: 'Registro não encontrado',
} as const

function renderFlyout(
  props: { recordId?: number; initialView?: RecordEditorView } = {},
) {
  const onSaved = vi.fn()
  const onClose = vi.fn()
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })

  render(
    <EuiProvider>
      <IntlProvider defaultLocale='pt-BR' locale='pt-BR'>
        <QueryClientProvider client={queryClient}>
          <ToastProvider>
            <RecordEditorFlyout
              database='work'
              onClose={onClose}
              onSaved={onSaved}
              {...props}
            />
          </ToastProvider>
        </QueryClientProvider>
      </IntlProvider>
    </EuiProvider>,
  )

  return { onSaved, onClose, queryClient }
}

/** Query results reach the components in a later task, so wait for it too. */
function refetchAndRender(queryClient: QueryClient) {
  return act(async () => {
    await queryClient.refetchQueries()
    await new Promise((resolve) => setTimeout(resolve, 0))
  })
}

function lastPayload(mock: ReturnType<typeof vi.fn>) {
  return mock.mock.calls.at(-1)?.[0]
}

describe('RecordEditorFlyout', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    isbnLookup.enabled = false
    openRecord.mockResolvedValue({ success: true, data: existingRecord })
    api.validateBibliographicMarc.mockResolvedValue({
      success: true,
      diagnostics: [],
    })
    api.saveBibliographicRecord.mockResolvedValue({
      success: true,
      message: 'Registro incluído com sucesso',
      data: existingRecord,
    })
  })

  it('catalogues a new record from the form into the current database', async () => {
    const { onSaved } = renderFlyout()

    const title = await screen.findByRole('textbox', {
      name: /título principal/i,
    })
    await userEvent.type(title, 'Iracema')
    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(onSaved).toHaveBeenCalledWith(existingRecord))

    const payload = lastPayload(api.saveBibliographicRecord)
    expect(payload).toMatchObject({
      id: 0,
      from: 'form',
      materialType: 'book',
      database: 'work',
    })
    expect(JSON.parse(payload.data)['245'][0].a).toEqual(['Iracema'])
    expect(
      await screen.findByText('Registro incluído com sucesso'),
    ).toBeInTheDocument()
  })

  it('switches to the MARC tab through the server conversion and saves from it', async () => {
    api.convertBibliographicRecord.mockResolvedValue({
      success: true,
      data: { ...existingRecord, marc: '245 10|aDom Casmurro (convertido)' },
    })
    renderFlyout({ recordId: 42 })

    expect(await screen.findByDisplayValue('Dom Casmurro')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('tab', { name: 'MARC' }))

    const marc = await screen.findByRole('textbox', {
      name: 'Registro em MARC',
    })
    expect(marc).toHaveTextContent('245 10|aDom Casmurro (convertido)')
    expect(lastPayload(api.convertBibliographicRecord)).toMatchObject({
      id: 42,
      from: 'form',
      database: 'main',
    })

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() =>
      expect(lastPayload(api.saveBibliographicRecord)).toMatchObject({
        id: 42,
        from: 'marc',
        data: '245 10|aDom Casmurro (convertido)',
      }),
    )
  })

  it('saves an existing record as a new one', async () => {
    renderFlyout({ recordId: 42 })

    await userEvent.click(
      await screen.findByRole('button', { name: 'Salvar como novo' }),
    )

    await waitFor(() =>
      expect(lastPayload(api.saveBibliographicRecord)).toMatchObject({
        id: 0,
        database: 'main',
      }),
    )
  })

  it('shows the server message when saving is refused', async () => {
    api.saveBibliographicRecord.mockResolvedValue({
      success: false,
      message_level: 'warning',
      message: 'Falha ao salvar o registro',
    })
    const { onSaved } = renderFlyout({ recordId: 42 })

    await userEvent.click(await screen.findByRole('button', { name: 'Salvar' }))

    expect(
      await screen.findByText('Não foi possível salvar o registro'),
    ).toBeInTheDocument()
    expect(
      screen.getByText(
        'Falha ao salvar o registro Suas alterações continuam no editor.',
      ),
    ).toBeInTheDocument()
    expect(onSaved).not.toHaveBeenCalled()
  })

  it('asks before discarding unsaved changes', async () => {
    const { onClose } = renderFlyout({ recordId: 42 })

    await userEvent.type(await screen.findByDisplayValue('Dom Casmurro'), '!')
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(onClose).not.toHaveBeenCalled()

    await userEvent.click(
      await screen.findByRole('button', { name: 'Descartar alterações' }),
    )

    expect(onClose).toHaveBeenCalled()
  })

  it.each([
    ['Esc', () => userEvent.keyboard('{Escape}')],
    [
      'the close button',
      () => userEvent.click(screen.getByRole('button', { name: /close/i })),
    ],
  ])('asks before %s discards unsaved changes', async (_, close) => {
    const { onClose } = renderFlyout({ recordId: 42 })

    await userEvent.type(await screen.findByDisplayValue('Dom Casmurro'), '!')
    await close()

    expect(
      await screen.findByText('Descartar as alterações não salvas?'),
    ).toBeInTheDocument()
    expect(onClose).not.toHaveBeenCalled()

    await userEvent.click(
      screen.getByRole('button', { name: 'Continuar editando' }),
    )

    expect(screen.getByDisplayValue('Dom Casmurro!')).toBeInTheDocument()
    expect(onClose).not.toHaveBeenCalled()
  })

  it('closes right away when nothing was changed', async () => {
    const { onClose } = renderFlyout({ recordId: 42 })

    await screen.findByDisplayValue('Dom Casmurro')
    await userEvent.keyboard('{Escape}')

    expect(onClose).toHaveBeenCalled()
    expect(
      screen.queryByText('Descartar as alterações não salvas?'),
    ).not.toBeInTheDocument()
  })

  it('warns before leaving the page with unsaved changes', async () => {
    renderFlyout({ recordId: 42 })

    const unload = () => {
      const event = new Event('beforeunload', { cancelable: true })
      window.dispatchEvent(event)

      return event.defaultPrevented
    }

    await screen.findByDisplayValue('Dom Casmurro')
    expect(unload()).toBe(false)

    await userEvent.type(screen.getByDisplayValue('Dom Casmurro'), '!')
    expect(unload()).toBe(true)
  })

  it('offers to retry when the record fails to load', async () => {
    openRecord.mockRejectedValueOnce(new Error('offline'))
    const { onClose } = renderFlyout({ recordId: 42 })

    expect(
      await screen.findByText('Não foi possível carregar o registro'),
    ).toBeInTheDocument()

    await userEvent.click(
      screen.getByRole('button', { name: 'Tentar novamente' }),
    )

    expect(await screen.findByDisplayValue('Dom Casmurro')).toBeInTheDocument()
    expect(onClose).not.toHaveBeenCalled()
  })

  it('shows the error when the server refuses to open the record', async () => {
    openRecord.mockResolvedValueOnce(refusedResponse)
    renderFlyout({ recordId: 42 })

    expect(
      await screen.findByText('Não foi possível carregar o registro'),
    ).toBeInTheDocument()
  })

  it.each([
    ['fails', () => openRecord.mockRejectedValueOnce(new Error('offline'))],
    [
      'is refused by the server',
      () => openRecord.mockResolvedValueOnce(refusedResponse),
    ],
  ])('keeps unsaved changes when a refetch %s', async (_, breakRefetch) => {
    const { queryClient } = renderFlyout({ recordId: 42 })

    await userEvent.type(await screen.findByDisplayValue('Dom Casmurro'), '!')

    breakRefetch()
    await refetchAndRender(queryClient)

    expect(openRecord).toHaveBeenCalledTimes(2)
    expect(screen.getByDisplayValue('Dom Casmurro!')).toBeInTheDocument()
    expect(
      screen.queryByText('Não foi possível carregar o registro'),
    ).not.toBeInTheDocument()

    // The next successful refetch must not reset the editor either.
    await refetchAndRender(queryClient)

    expect(screen.getByDisplayValue('Dom Casmurro!')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() =>
      expect(api.saveBibliographicRecord).toHaveBeenCalledTimes(1),
    )
    const payload = lastPayload(api.saveBibliographicRecord)
    expect(payload).toMatchObject({ id: 42, database: 'main' })
    expect(JSON.parse(payload.data)['245'][0].a).toEqual(['Dom Casmurro!'])
  })

  it('does not save a record without a title and points to the field', async () => {
    const { onSaved } = renderFlyout()

    const title = await screen.findByRole('textbox', {
      name: /título principal/i,
    })
    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(
      await screen.findByText(
        'Informe o título principal para salvar o registro.',
      ),
    ).toBeInTheDocument()
    await waitFor(() => expect(title).toHaveFocus())
    expect(title).toBeInvalid()
    expect(api.saveBibliographicRecord).not.toHaveBeenCalled()

    await userEvent.type(title, 'Iracema')

    expect(
      screen.queryByText('Informe o título principal para salvar o registro.'),
    ).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(onSaved).toHaveBeenCalled())
  })

  it('does not save MARC without a 245 title', async () => {
    api.convertBibliographicRecord.mockResolvedValue({
      success: true,
      data: { ...existingRecord, marc: '100 1_|aAssis, Machado de' },
    })
    renderFlyout({ recordId: 42 })

    await screen.findByDisplayValue('Dom Casmurro')
    await userEvent.click(screen.getByRole('tab', { name: 'MARC' }))
    const marc = await screen.findByRole('textbox', {
      name: 'Registro em MARC',
    })

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(
      await screen.findByText(
        'Informe o título principal (campo 245, subcampo a) para salvar o registro.',
      ),
    ).toBeInTheDocument()
    await waitFor(() => expect(marc).toHaveFocus())
    expect(api.saveBibliographicRecord).not.toHaveBeenCalled()
  })

  it('flags MARC lines the server rejects while typing and does not save them', async () => {
    api.convertBibliographicRecord.mockResolvedValue({
      success: true,
      data: { ...existingRecord, marc: '245 10|aDom Casmurro\n650 1' },
    })
    api.validateBibliographicMarc.mockResolvedValue({
      success: true,
      diagnostics: [
        {
          line: 2,
          from: 4,
          to: 5,
          severity: 'error',
          code: 'missing_indicators',
        },
      ],
    })
    renderFlyout({ recordId: 42 })

    await screen.findByDisplayValue('Dom Casmurro')
    await userEvent.click(screen.getByRole('tab', { name: 'MARC' }))
    const marc = await screen.findByRole('textbox', {
      name: 'Registro em MARC',
    })

    expect(
      await screen.findByText(
        '1 linha impede salvar o registro. Passe o mouse sobre o trecho sublinhado para ver o motivo.',
      ),
    ).toBeInTheDocument()
    expect(api.validateBibliographicMarc).toHaveBeenCalledWith(
      '245 10|aDom Casmurro\n650 1',
    )

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(marc).toHaveFocus())
    expect(api.saveBibliographicRecord).not.toHaveBeenCalled()
  })

  describe('ISBN lookup', () => {
    const book = {
      isbn: '9788535914849',
      provider: 'open-library',
      marc: '',
      datafields: [
        {
          tag: '020',
          ind1: ' ',
          ind2: ' ',
          subfields: [{ code: 'a', value: '9788535914849' }],
        },
        {
          tag: '245',
          ind1: '1',
          ind2: '0',
          subfields: [{ code: 'a', value: '1984' }],
        },
      ],
    }

    beforeEach(() => {
      isbnLookup.enabled = true
      isbnLookup.lookupBook.mockResolvedValue(book)
    })

    it('is not offered when no provider is configured', async () => {
      isbnLookup.enabled = false
      renderFlyout()

      await screen.findByRole('textbox', { name: /título principal/i })

      expect(
        screen.queryByRole('textbox', { name: 'Preencher por ISBN' }),
      ).not.toBeInTheDocument()
    })

    it('fills a new record from the ISBN and saves it', async () => {
      const { onSaved } = renderFlyout()

      await userEvent.type(
        await screen.findByRole('textbox', { name: 'Preencher por ISBN' }),
        '978-85-359-1484-9{Enter}',
      )

      expect(
        await screen.findByRole('textbox', { name: /título principal/i }),
      ).toHaveValue('1984')
      expect(isbnLookup.lookupBook).toHaveBeenCalledWith(
        '9788535914849',
        expect.anything(),
      )
      expect(
        screen.getByRole('textbox', { name: 'Preencher por ISBN' }),
      ).toHaveValue('9788535914849')
      expect(
        await screen.findByText(
          'Campos preenchidos a partir do ISBN. Revise-os antes de salvar.',
        ),
      ).toBeInTheDocument()

      await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
      await waitFor(() => expect(onSaved).toHaveBeenCalled())

      const json = JSON.parse(lastPayload(api.saveBibliographicRecord).data)
      expect(json['020'][0].a).toEqual(['9788535914849'])
      expect(json['245'][0]).toMatchObject({
        ind1: '1',
        ind2: '0',
        a: ['1984'],
      })
    })

    it('asks before replacing fields that already have values', async () => {
      renderFlyout({ recordId: 42 })

      await screen.findByDisplayValue('Dom Casmurro')
      await userEvent.type(
        screen.getByRole('textbox', { name: 'Preencher por ISBN' }),
        '9788535914849',
      )
      await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))

      expect(
        await screen.findByText(
          'Alguns campos encontrados para este ISBN já estão preenchidos e serão substituídos (245).',
        ),
      ).toBeInTheDocument()

      await userEvent.click(
        screen.getByRole('button', { name: 'Manter os valores atuais' }),
      )
      expect(screen.getByDisplayValue('Dom Casmurro')).toBeInTheDocument()

      await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))
      await userEvent.click(
        await screen.findByRole('button', { name: 'Substituir' }),
      )

      expect(await screen.findByDisplayValue('1984')).toBeInTheDocument()
      expect(screen.queryByDisplayValue('Dom Casmurro')).not.toBeInTheDocument()
    })

    it('looks up a scanned ISBN', async () => {
      resetScanner()
      renderFlyout()

      await userEvent.click(
        await screen.findByRole('button', {
          name: 'Escanear código de barras',
        }),
      )
      await waitFor(() => {
        expect(scannerState.callback).not.toBeNull()
      })
      emitScan('9788535914849')

      expect(
        await screen.findByRole('textbox', { name: /título principal/i }),
      ).toHaveValue('1984')
      expect(isbnLookup.lookupBook).toHaveBeenCalledWith(
        '9788535914849',
        expect.anything(),
      )
    })

    it('keeps the leading zero of a scanned ISBN-10', async () => {
      resetScanner()
      renderFlyout()

      await userEvent.click(
        await screen.findByRole('button', {
          name: 'Escanear código de barras',
        }),
      )
      await waitFor(() => {
        expect(scannerState.callback).not.toBeNull()
      })
      emitScan('0306406152')

      await waitFor(() => {
        expect(isbnLookup.lookupBook).toHaveBeenCalledWith(
          '0306406152',
          expect.anything(),
        )
      })
    })

    it('flags a malformed ISBN in the field without calling the provider', async () => {
      renderFlyout()

      const field = await screen.findByRole('textbox', {
        name: 'Preencher por ISBN',
      })

      await userEvent.type(field, '12345{Enter}')

      expect(field).toBeInvalid()
      expect(field).toHaveAccessibleDescription(
        expect.stringContaining('Informe um ISBN válido com 10 ou 13 dígitos.'),
      )
      expect(isbnLookup.lookupBook).not.toHaveBeenCalled()

      // Editing the ISBN clears the error until the next search.
      await userEvent.type(field, '6')

      expect(field).toBeValid()
    })

    it('flags an ISBN the server rejects in the field', async () => {
      isbnLookup.lookupBook.mockRejectedValue(
        new ResponseError(new Response(null, { status: 400 }), 'HTTP 400'),
      )
      renderFlyout()

      const field = await screen.findByRole('textbox', {
        name: 'Preencher por ISBN',
      })

      await userEvent.type(field, '9788535914840{Enter}')

      await waitFor(() => expect(field).toBeInvalid())
      expect(field).toHaveAccessibleDescription(
        expect.stringContaining('Informe um ISBN válido com 10 ou 13 dígitos.'),
      )
    })

    it.each([
      [404, 'ISBN não encontrado no provedor de metadados.'],
      [
        503,
        'A consulta por ISBN está temporariamente indisponível. Preencha o registro manualmente.',
      ],
    ])('explains a %i from the provider', async (status, message) => {
      isbnLookup.lookupBook.mockRejectedValue(
        new ResponseError(new Response(null, { status }), `HTTP ${status}`),
      )
      renderFlyout()

      await userEvent.type(
        await screen.findByRole('textbox', { name: 'Preencher por ISBN' }),
        '9788535914849{Enter}',
      )

      expect(await screen.findByText(message)).toBeInTheDocument()
    })
  })

  it('offers holdings only once the record is saved', async () => {
    renderFlyout()

    await screen.findByRole('textbox', { name: /título principal/i })

    expect(
      screen.queryByRole('tab', { name: /exemplares/i }),
    ).not.toBeInTheDocument()
  })

  it('opens on the holdings and keeps record edits when going back', async () => {
    renderFlyout({ recordId: 42, initialView: 'holdings' })

    expect(
      await screen.findByText('Nenhum exemplar cadastrado'),
    ).toBeInTheDocument()
    // Holdings are saved on their own, so the record's save buttons go.
    expect(
      screen.queryByRole('button', { name: 'Salvar' }),
    ).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('tab', { name: 'Formulário' }))
    await userEvent.type(await screen.findByDisplayValue('Dom Casmurro'), '!')
    await userEvent.click(screen.getByRole('tab', { name: /exemplares/i }))
    await screen.findByText('Nenhum exemplar cadastrado')
    await userEvent.click(screen.getByRole('tab', { name: 'Formulário' }))

    expect(await screen.findByDisplayValue('Dom Casmurro!')).toBeInTheDocument()
    expect(api.convertBibliographicRecord).not.toHaveBeenCalled()
  })
})
