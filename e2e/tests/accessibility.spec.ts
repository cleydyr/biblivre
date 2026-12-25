import { expect, test, type Page } from '@playwright/test'

import { login, selectedSchema } from './helpers/auth'
import { expectNoAxeViolations } from './helpers/axe'
import { enableFeatures } from './helpers/features'

const FEATURES = [
  'cataloging_bibliographic',
  'circulation_lending_prototype',
  'search_excel_export',
  'search_intelligent',
]

const PAGES = [
  { path: '/spa/search', heading: 'Pesquisa Bibliográfica' },
  { path: '/spa/search/intelligent', heading: 'Pesquisa Inteligente' },
  {
    path: '/spa/cataloging/bibliographic',
    heading: 'Catalogação Bibliográfica',
  },
  { path: '/spa/circulation_user', heading: 'Circulação' },
  { path: '/spa/circulation_lending', heading: 'Empréstimo' },
  { path: '/spa/circulation_return', heading: 'Devolução' },
  { path: '/spa/circulation_reservation', heading: 'Reservas' },
  { path: '/spa/reports', heading: 'Relatórios personalizados' },
]

async function expectAccessiblePage(
  page: Page,
  heading: string,
  title = heading,
): Promise<void> {
  await expect(
    page.getByRole('heading', { name: heading, level: 1 }),
  ).toBeVisible()
  await expect(page).toHaveTitle(`${title} – Biblivre`)
  await expect(page.getByRole('main')).toHaveCount(1)
  await expectNoAxeViolations(page)
}

async function createRecord(page: Page, title: string): Promise<number> {
  const response = await page.request.post('/', {
    headers: { 'X-Biblivre-Schema': await selectedSchema(page) },
    form: {
      controller: 'json',
      module: 'cataloging.bibliographic',
      action: 'save',
      id: '0',
      from: 'marc',
      data: `000 00000nam a2200000 a 4500\n100 1_|aAutor E2E\n245 10|a${title}`,
      material_type: 'book',
      database: 'main',
    },
  })
  const body = await response.json()

  expect(body.success, body.message).toBe(true)

  return body.data.id
}

test.describe('Accessibility', () => {
  test.beforeEach(async ({ page }) => {
    await enableFeatures(page, FEATURES)
  })

  test('login page', async ({ page }) => {
    await page.goto('/spa/login')
    await expectAccessiblePage(page, 'Entrar')
  })

  for (const { path, heading } of PAGES) {
    test(`page ${path}`, async ({ page }) => {
      await login(page)
      await page.goto(path)
      await expectAccessiblePage(page, heading)
    })
  }

  test('search results and record page', async ({ page }) => {
    const title = `Registro E2E ${Date.now()}`

    await login(page)
    const recordId = await createRecord(page, title)

    await page.goto('/spa/search')
    await page.getByRole('button', { name: 'Listar todos' }).click()
    await expect(page.getByRole('cell', { name: title })).toBeVisible()
    await expectAccessiblePage(page, 'Pesquisa Bibliográfica')

    await page.goto(`/spa/record/${recordId}`)
    await expect(page.getByRole('main').getByText(title).first()).toBeVisible()
    await expectAccessiblePage(
      page,
      'Registro Bibliográfico',
      `${title} – Registro Bibliográfico`,
    )
  })

  test('page to replace the shipped password', async ({ page }) => {
    // The global setup already replaced it, so only the session answer is faked.
    await page.route('/', (route) =>
      route.request().postData()?.includes('action=session')
        ? route.fulfill({
            json: {
              success: true,
              logged: true,
              username: 'admin',
              password_change_required: true,
            },
          })
        : route.fallback(),
    )

    await page.goto('/spa/search')
    await expectAccessiblePage(page, 'Escolha uma nova senha')
  })

  test('refused page explains why and offers to sign in', async ({ page }) => {
    await page.goto('/spa/circulation_user')
    await expectAccessiblePage(page, 'Acesso não permitido')

    await page
      .getByRole('main')
      .getByRole('button', { name: 'Entrar no sistema' })
      .click()
    await expect(page).toHaveURL(/\/spa\/login/)
  })

  for (const path of ['/spa/does-not-exist', '/spa/record/not-a-number']) {
    test(`unknown page ${path}`, async ({ page }) => {
      await page.goto(path)
      await expectAccessiblePage(page, 'Página não encontrada')
    })
  }
})

test('a page whose feature is off shows the not found message', async ({
  page,
}) => {
  await page.goto('/spa/search/intelligent')
  await expectAccessiblePage(page, 'Página não encontrada')
})
