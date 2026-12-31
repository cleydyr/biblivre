import { expect, test } from '@playwright/test'

import { login, navigateToClassicCirculationUsers } from './helpers/auth'

type ClassicMessage = {
  message: string
  message_level: string
  sticky?: boolean
}

test('classic messages use live regions and support keyboard dismissal', async ({
  page,
}) => {
  await login(page)
  await navigateToClassicCirculationUsers(page)

  const show = (config: ClassicMessage) =>
    page.evaluate((options) => {
      const { Core } = window as unknown as {
        Core: { msg: (message: ClassicMessage) => void }
      }
      Core.msg(options)
    }, config)

  const messages = page.locator('#messages')
  const alert = messages.getByRole('alert')
  const status = messages.getByRole('status')
  await expect(alert).toHaveAttribute('aria-live', 'assertive')
  await expect(status).toHaveAttribute('aria-live', 'polite')

  const link = page.locator('#title h1 a')
  await link.focus()
  const prior = 'Falha anterior.'
  await show({ message: prior, message_level: 'error', sticky: true })

  for (const [level, text, key] of [
    ['success', 'Alterações salvas.', 'Space'],
    ['error', 'Não foi possível salvar.', 'Enter'],
  ] as const) {
    await show({ message: text, message_level: level })

    const region = level === 'error' ? alert : status
    const message = region.locator('.message').filter({ hasText: text })
    await expect(message).toBeVisible()
    await expect(messages.locator('.message').first()).toContainText(text)
    await expect(link).toBeFocused()

    await message.getByRole('button', { name: 'Fechar' }).press(key)
    await expect(message).toHaveCount(0)
    await expect(messages.getByText(prior, { exact: true })).toBeVisible()
    await expect(link).toBeFocused()
  }

  await show({ message: 'Aguarde.', message_level: 'normal' })
  await status.getByRole('button', { name: 'Fechar' }).focus()
  await show({ message: 'Falha ao salvar.', message_level: 'error' })
  await expect(link).toBeFocused()
})
