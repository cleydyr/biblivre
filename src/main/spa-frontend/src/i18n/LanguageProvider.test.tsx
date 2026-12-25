import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { FormattedMessage } from 'react-intl'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  LanguageAnnouncement,
  LanguageSelector,
} from '../components/LanguageSelector'
import { useLegacyTranslator } from '../legacy_translations/context'
import { ToastProvider } from '../toasts/ToastProvider'

import LanguageProvider from './LanguageProvider'

import type { LibraryTranslations } from '../generated-sources'

const LANGUAGES = [
  { code: 'en-US', name: 'English (United States)' },
  { code: 'es', name: 'Español (Internacional)' },
  { code: 'fr-FR', name: 'Français' },
  { code: 'pt-BR', name: 'Português (Brasil)' },
]

const PHONE_KEY = 'circulation.custom.user_field.phone_cel'

const ANSWERS: Partial<Record<string, Partial<LibraryTranslations>>> = {
  'pt-BR': {
    labels: { 'common.save': 'Gravar', [PHONE_KEY]: 'WhatsApp' },
    customized: ['common.save', PHONE_KEY],
  },
  es: {
    labels: { 'common.save': 'Guardar', [PHONE_KEY]: 'Teléfono móvil' },
    customized: [],
  },
}

let sessionLanguage: string

/** Stands in for the server, which keeps the language in the session. */
function answer(url: string) {
  const requested = new URL(url, 'http://localhost').searchParams.get('i18n')

  sessionLanguage = requested ?? sessionLanguage

  return Promise.resolve(
    new Response(
      JSON.stringify({
        language: sessionLanguage,
        languages: LANGUAGES,
        labels: {},
        customized: [],
        ...ANSWERS[sessionLanguage],
      }),
    ),
  )
}

const fetchMock = vi.fn(answer)

const Labels = () => {
  const { getLegacyUserFieldTranslation } = useLegacyTranslator()

  return (
    <ul>
      <li>
        <FormattedMessage defaultMessage='Salvar' id='common.save' />
      </li>
      <li>
        <FormattedMessage defaultMessage='Cancelar' id='common.cancel' />
      </li>
      <li>{getLegacyUserFieldTranslation('phone_cel')}</li>
    </ul>
  )
}

function renderApp() {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <LanguageProvider
        defaultMessages={{
          'common.save': 'Salvar',
          'common.cancel': 'Cancelar',
        }}
      >
        <EuiProvider>
          <ToastProvider>
            <LanguageAnnouncement />
            <LanguageSelector />
            <Labels />
          </ToastProvider>
        </EuiProvider>
      </LanguageProvider>
    </QueryClientProvider>,
  )
}

describe('LanguageProvider', () => {
  beforeEach(() => {
    sessionLanguage = 'pt-BR'
    document.documentElement.lang = 'pt-BR'
    fetchMock.mockReset().mockImplementation(answer)
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('shows the labels the library has customised', async () => {
    renderApp()

    expect(await screen.findByText('Gravar')).toBeVisible()
    expect(screen.getByText('WhatsApp')).toBeVisible()
    expect(screen.getByText('Cancelar')).toBeVisible()
  })

  it('starts in the language of the session', async () => {
    sessionLanguage = 'es'
    renderApp()

    expect(await screen.findByText('Guardar')).toBeVisible()
    expect(document.documentElement).toHaveAttribute('lang', 'es')
  })

  it('switches the text, the labels and the page language', async () => {
    const user = userEvent.setup()
    renderApp()

    const button = await screen.findByRole('button', {
      name: 'Idioma: Português (Brasil)',
    })
    await user.click(button)

    const list = await screen.findByRole('list', { name: 'Idioma' })
    expect(
      within(list).getByRole('button', { name: 'Português (Brasil)' }),
    ).toHaveAttribute('aria-current', 'true')

    const spanish = within(list).getByRole('button', {
      name: 'Español (Internacional)',
    })
    // Screen readers pronounce each language's name in that language.
    expect(spanish).toHaveAttribute('lang', 'es')
    await user.click(spanish)

    expect(await screen.findByText('Guardar')).toBeVisible()
    expect(screen.getByText('Teléfono móvil')).toBeVisible()
    expect(document.documentElement).toHaveAttribute('lang', 'es')
    expect(
      await screen.findByText('Página en Español (Internacional)'),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Idioma: Español (Internacional)' }),
    ).toBeInTheDocument()
  })

  it('offers only languages the app is translated into', async () => {
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('button', { name: /^Idioma/ }))
    await screen.findByRole('list', { name: 'Idioma' })

    expect(screen.queryByText('Français')).not.toBeInTheDocument()
  })

  it('keeps the language and says so when the switch fails', async () => {
    const user = userEvent.setup()
    renderApp()

    await user.click(await screen.findByRole('button', { name: /^Idioma/ }))
    const list = await screen.findByRole('list', { name: 'Idioma' })

    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    await user.click(within(list).getByRole('button', { name: /^English/ }))

    expect(
      await screen.findByText('Não foi possível mudar o idioma'),
    ).toBeInTheDocument()
    expect(document.documentElement).toHaveAttribute('lang', 'pt-BR')
  })

  it('keeps the served language when the labels cannot be loaded', async () => {
    document.documentElement.lang = 'es'
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

    renderApp()

    await waitFor(() => expect(fetchMock).toHaveBeenCalled())
    expect(screen.getByText('Guardar')).toBeVisible()
    expect(document.documentElement).toHaveAttribute('lang', 'es')
  })
})
