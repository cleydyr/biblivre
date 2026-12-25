import { expect, test, type Browser, type Page } from '@playwright/test'

import { login, loginAs, navigateToCirculationPage } from './helpers/auth'
import { expectNoAxeViolations } from './helpers/axe'
import {
  createReader,
  createReaderLogin,
  createRecord,
  type ReaderLogin,
} from './helpers/seed'

async function searchRecord(page: Page, title: string) {
  await page
    .getByRole('searchbox', { name: 'Título, autor, assunto ou ISBN' })
    .fill(title)
  await page.keyboard.press('Enter')
}

async function reserve(page: Page, title: string) {
  await searchRecord(page, title)
  await page.getByRole('button', { name: `Reservar ${title}` }).click()
  await expect(
    page.getByRole('heading', { name: /^Registros reservados: 1/ }),
  ).toBeVisible()
}

async function cancelReservation(page: Page, title: string) {
  await page
    .getByRole('button', { name: `Excluir reserva de ${title}` })
    .click()
  await page
    .getByRole('alertdialog', { name: 'Excluir reserva?' })
    .getByRole('button', { name: 'Excluir reserva', exact: true })
    .click()

  // The button that had the focus is gone; it must not be lost.
  await expect(
    page.getByRole('heading', { name: /^Registros reservados: 0/ }),
  ).toBeFocused()
}

/** Signs a reader in on a separate browser session. */
async function openAsReader(browser: Browser, readerLogin: ReaderLogin) {
  const context = await browser.newContext()
  const page = await context.newPage()

  await loginAs(page, readerLogin.username, readerLogin.password)

  return page
}

test.describe('Reservations', () => {
  test('staff reserve and cancel for a reader', async ({ page }) => {
    const suffix = Date.now()
    const title = `E2E Reserva ${suffix}`
    const readerName = `E2E Leitor ${suffix}`

    await login(page)
    await createRecord(page, title)
    await createReader(page, readerName)

    await navigateToCirculationPage(page, 'Reservas')

    await page
      .getByRole('searchbox', { name: 'Pesquisar Leitor' })
      .fill(readerName)
    await page.keyboard.press('Enter')
    await expect(
      page.getByRole('region', { name: 'Leitores encontrados' }),
    ).toBeVisible()
    await expectNoAxeViolations(page)
    await page.getByRole('button', { name: `Selecionar ${readerName}` }).click()
    await expect(page.getByRole('heading', { name: readerName })).toBeFocused()

    await reserve(page, title)
    await expect(
      page
        .getByRole('listitem')
        .filter({ hasText: `${readerName} (matrícula` })
        .first(),
    ).toBeVisible()

    await cancelReservation(page, title)
  })

  test('readers reserve and cancel for themselves', async ({
    page,
    browser,
  }) => {
    const suffix = Date.now()
    const title = `E2E Reserva própria ${suffix}`

    await login(page)
    await createRecord(page, title)
    // A reader without a login first, so that reader ids and login ids differ.
    await createReader(page, `E2E Sem login ${suffix}`)
    const readerId = await createReader(page, `E2E Leitora ${suffix}`)
    const readerLogin = await createReaderLogin(page, readerId)

    const readerPage = await openAsReader(browser, readerLogin)
    await navigateToCirculationPage(readerPage, 'Reservas do Leitor')

    await reserve(readerPage, title)
    await expectNoAxeViolations(readerPage)
    await cancelReservation(readerPage, title)

    await readerPage.reload()
    await expect(readerPage.getByText('Nenhuma reserva ativa.')).toBeVisible()
    await readerPage.context().close()
  })

  test('readers page through the records', async ({ page, browser }) => {
    const suffix = Date.now()
    const word = `Paginado${suffix}`

    await login(page)

    // One more than fits in a page of 25.
    for (let index = 1; index <= 26; index += 1) {
      await createRecord(page, `${word} ${index}`)
    }

    const readerId = await createReader(page, `E2E Paginação ${suffix}`)
    const readerLogin = await createReaderLogin(page, readerId)

    const readerPage = await openAsReader(browser, readerLogin)
    await navigateToCirculationPage(readerPage, 'Reservas do Leitor')
    await searchRecord(readerPage, word)
    await readerPage
      .getByRole('navigation', { name: 'Páginas de registros' })
      .getByRole('button', { name: 'Página 2 de 2' })
      .click()

    await expect(
      readerPage.getByText('26 registros encontrados, página 2 de 2').last(),
    ).toBeVisible()
    await expect(
      readerPage.getByRole('button', { name: /^Reservar / }),
    ).toHaveCount(1)
    await readerPage.context().close()
  })
})
