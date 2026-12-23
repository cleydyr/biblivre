import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { fetchLoginSession } from '../api-helpers/login'
import checkMenuPermission from '../api-helpers/menu'
import { ACTIONS } from '../api-helpers/menu/constants'

import RequireMenuPermission from './RequireMenuPermission'

vi.mock('../api-helpers/menu', () => ({ default: vi.fn() }))
vi.mock('../api-helpers/login', () => ({ fetchLoginSession: vi.fn() }))

const refusal = {
  success: false,
  message_level: 'warning',
  message: 'Sem permissão',
} as const

function renderPage() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })

  return render(
    <EuiProvider>
      <IntlProvider locale='pt-BR' messages={{}}>
        <QueryClientProvider client={queryClient}>
          <MemoryRouter>
            <RequireMenuPermission action={ACTIONS.CIRCULATION_USER}>
              <p>Conteúdo</p>
            </RequireMenuPermission>
          </MemoryRouter>
        </QueryClientProvider>
      </IntlProvider>
    </EuiProvider>,
  )
}

describe('RequireMenuPermission', () => {
  beforeEach(() => {
    vi.mocked(fetchLoginSession).mockResolvedValue({
      success: true,
      logged: false,
    })
  })

  it('shows the page to a user with permission', async () => {
    vi.mocked(checkMenuPermission).mockResolvedValue({ success: true })
    renderPage()

    expect(await screen.findByText('Conteúdo')).toBeVisible()
  })

  it('does not say access is refused while the check is running', () => {
    vi.mocked(checkMenuPermission).mockReturnValue(new Promise(() => undefined))
    renderPage()

    expect(
      screen.getByRole('heading', { name: 'Carregando página', level: 1 }),
    ).toBeVisible()
  })

  it('offers to sign in to a refused visitor', async () => {
    vi.mocked(checkMenuPermission).mockResolvedValue(refusal)
    renderPage()

    expect(
      await screen.findByRole('button', { name: 'Entrar no sistema' }),
    ).toBeVisible()
    expect(document.title).toBe('Acesso não permitido – Biblivre')
    expect(screen.queryByText('Conteúdo')).not.toBeInTheDocument()
  })

  it('tells a refused signed-in user to ask the administrator', async () => {
    vi.mocked(checkMenuPermission).mockResolvedValue(refusal)
    vi.mocked(fetchLoginSession).mockResolvedValue({
      success: true,
      logged: true,
      username: 'leitor',
      password_change_required: false,
    })
    renderPage()

    expect(
      await screen.findByText(/fale com o administrador da biblioteca/),
    ).toBeVisible()
    expect(
      screen.queryByRole('button', { name: 'Entrar no sistema' }),
    ).not.toBeInTheDocument()
  })

  it('lets the user retry when the check fails', async () => {
    vi.mocked(checkMenuPermission).mockRejectedValueOnce(new Error('HTTP 500'))
    vi.mocked(checkMenuPermission).mockResolvedValueOnce({ success: true })
    renderPage()

    await userEvent.click(
      await screen.findByRole('button', { name: 'Tentar novamente' }),
    )

    expect(await screen.findByText('Conteúdo')).toBeVisible()
  })
})
