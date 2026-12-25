import { expect, type Page } from '@playwright/test'

import { PASSWORD, USERNAME } from './credentials'

const SCHEMA_STORAGE_KEY = 'biblivre.selectedSchema'

export async function login(page: Page): Promise<void> {
  await loginAs(page, USERNAME, PASSWORD)
}

export async function loginAs(
  page: Page,
  username: string,
  password: string,
): Promise<void> {
  await page.goto('/spa/login')

  await page.getByRole('textbox', { name: 'Usuário' }).fill(username)
  await page.locator('input[name="password"]').fill(password)
  await page
    .getByRole('button', { name: 'Entrar', exact: true })
    .click()

  await expect(page).toHaveURL(/\/spa\/search/)

  await page.waitForFunction(
    (storageKey) => localStorage.getItem(storageKey) !== null,
    SCHEMA_STORAGE_KEY,
  )
}

export async function selectedSchema(page: Page): Promise<string> {
  const schema = await page.evaluate(
    (storageKey) => localStorage.getItem(storageKey),
    SCHEMA_STORAGE_KEY,
  )

  expect(schema).toBeTruthy()

  return schema as string
}

export async function navigateToClassicCirculationUsers(
  page: Page,
): Promise<void> {
  const schema = await selectedSchema(page)

  await page.goto(`/${schema}/?action=circulation_user`)
  await expect(page.locator('#circulation_user')).toBeVisible()
}

export async function navigateToCirculationUsers(page: Page): Promise<void> {
  const circulationNav = page.getByRole('button', { name: 'Circulação' })

  if (await circulationNav.isVisible()) {
    await circulationNav.click()
  }

  const usersNav = page.getByRole('button', {
    name: 'Cadastro de usuários',
  })

  await expect(usersNav).toBeEnabled()
  await usersNav.click()

  await expect(page).toHaveURL(/\/spa\/circulation_user/)
  await expect(
    page.getByRole('heading', { name: 'Circulação', level: 1 }),
  ).toBeVisible()
}

/** Opens a page of the Circulação menu, whose title is also its heading. */
export async function navigateToCirculationPage(
  page: Page,
  name: string,
): Promise<void> {
  const circulationNav = page.getByRole('button', { name: 'Circulação' })
  const pageNav = page.getByRole('button', { name, exact: true })

  await circulationNav.click()
  await expect(pageNav).toBeEnabled()
  await pageNav.click()

  await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible()
}

export async function navigateToReports(page: Page): Promise<void> {
  const administrationNav = page.getByRole('button', { name: 'Administração' })

  if (await administrationNav.isVisible()) {
    await administrationNav.click()
  }

  const reportsNav = page.getByRole('button', {
    name: 'Relatórios personalizados',
  })

  await expect(reportsNav).toBeEnabled()
  await reportsNav.click()

  await expect(page).toHaveURL(/\/spa\/reports/)
  await expect(
    page.getByRole('heading', { name: 'Relatórios personalizados', level: 1 }),
  ).toBeVisible()
}
