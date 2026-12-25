import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { changePasswordWithLegacyEndpoint } from '../api-helpers/login'

import ChangePasswordPage from './ChangePasswordPage'

vi.mock('../api-helpers/login', () => ({
  changePasswordWithLegacyEndpoint: vi.fn(),
}))

const changePassword = vi.mocked(changePasswordWithLegacyEndpoint)

async function fillAndSubmit() {
  const { container } = render(
    <EuiProvider>
      <IntlProvider locale='pt-BR' messages={{}}>
        <QueryClientProvider client={new QueryClient()}>
          <ChangePasswordPage />
        </QueryClientProvider>
      </IntlProvider>
    </EuiProvider>,
  )

  const field = (name: string) =>
    container.querySelector<HTMLInputElement>(`input[name="${name}"]`)!

  await userEvent.type(field('current_password'), 'old')
  await userEvent.type(field('new_password'), 'new one')
  await userEvent.type(field('repeat_password'), 'new one')
  await userEvent.click(screen.getByRole('button', { name: 'Trocar senha' }))
}

describe('ChangePasswordPage', () => {
  beforeEach(() => {
    changePassword.mockReset()
  })

  it('sends the three passwords', async () => {
    changePassword.mockResolvedValue({ success: true })

    await fillAndSubmit()

    expect(changePassword).toHaveBeenCalledWith({
      currentPassword: 'old',
      newPassword: 'new one',
      repeatPassword: 'new one',
    })
  })

  it('shows why the server refused the new password', async () => {
    changePassword.mockResolvedValue({
      success: false,
      message_level: 'warning',
      message: 'Formulário inválido',
      errors: [{ new_password: 'A nova senha não pode ser a senha padrão' }],
    })

    await fillAndSubmit()

    expect(
      await screen.findByText('A nova senha não pode ser a senha padrão'),
    ).toBeVisible()
  })
})
