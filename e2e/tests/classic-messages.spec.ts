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

  const stickyClose = messages
    .locator('.sticky')
    .getByRole('button', { name: 'Fechar' })
  const statusClose = status.getByRole('button', { name: 'Fechar' })

  await stickyClose.focus()
  await show({ message: 'Aguarde.', message_level: 'normal' })
  await statusClose.press('Space')
  await expect(stickyClose).toBeFocused()

  // This time, close the older notice first.
  await show({ message: 'Aguarde.', message_level: 'normal' })
  await stickyClose.press('Space')
  await expect(stickyClose).toHaveCount(0)
  await statusClose.focus()
  await show({ message: 'Falha ao salvar.', message_level: 'error' })
  await expect(link).toBeFocused()
})

test('Enter on a notice dismisses it without confirming an open popup', async ({
  page,
}) => {
  await login(page)
  await navigateToClassicCirculationUsers(page)

  await page.evaluate(() => {
    const { Core } = window as unknown as {
      Core: {
        msg: (message: ClassicMessage) => void
        popup: (options: { title: string; okHandler: () => boolean }) => void
      }
    }
    Core.msg({ message: 'Verifique o endereço.', message_level: 'error' })
    Core.popup({ title: 'Confirmar alteração?', okHandler: () => true })
  })

  const popup = page.locator('.popup').filter({ hasText: 'Confirmar alteração?' })
  const close = page
    .locator('#messages')
    .getByRole('button', { name: 'Fechar' })
  await expect(popup).toBeVisible()
  await close.press('Enter')
  await expect(popup).toBeVisible()
  await expect(close).toHaveCount(0)
  await page.keyboard.press('Escape')
  await expect(popup).toHaveCount(0)
})
