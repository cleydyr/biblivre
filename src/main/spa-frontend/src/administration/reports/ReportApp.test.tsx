import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { setStoredSchema } from '../../api-helpers/schema/storage'
import { ToastProvider } from '../../toasts/ToastProvider'

import ReportApp from './ReportApp'

const ERROR = 'Modelo de relatório recusado'

function renderApp() {
  render(
    <IntlProvider locale='pt-BR' onError={() => {}}>
      <EuiProvider>
        <QueryClientProvider client={new QueryClient()}>
          <ToastProvider>
            <ReportApp />
          </ToastProvider>
        </QueryClientProvider>
      </EuiProvider>
    </IntlProvider>,
  )
}

describe('ReportApp upload errors', () => {
  beforeEach(() => {
    setStoredSchema('single')
    vi.stubGlobal(
      'fetch',
      vi.fn((_url: string, init?: RequestInit) =>
        Promise.resolve(
          init?.method === 'POST'
            ? Response.json({ message: ERROR }, { status: 400 })
            : Response.json([]),
        ),
      ),
    )
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.clear()
  })

  it('shows them inside the flyout and discards them when it closes', async () => {
    const user = userEvent.setup()
    renderApp()

    await user.click(screen.getByRole('button', { name: 'Novo modelo' }))
    const flyout = await screen.findByRole('dialog')
    await user.upload(
      flyout.querySelector<HTMLInputElement>('input[type="file"]')!,
      new File(['<jasperReport/>'], 'report.jrxml'),
    )

    const submit = within(flyout).getByRole('button', { name: 'Enviar' })
    await user.click(submit)
    await within(flyout).findByText(ERROR, { selector: '.euiCallOut p' })
    await user.click(submit)
    await waitFor(() =>
      expect(flyout.querySelectorAll('.euiCallOut')).toHaveLength(2),
    )
    expect(document.querySelectorAll('.euiCallOut')).toHaveLength(2)

    await user.click(
      flyout.querySelector('[data-test-subj="euiFlyoutCloseButton"]')!,
    )
    await waitFor(() =>
      expect(document.querySelectorAll('.euiCallOut')).toHaveLength(0),
    )
  })
})
