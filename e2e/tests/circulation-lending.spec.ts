import { expect, test, type Page, type Response } from '@playwright/test'

import { login, navigateToCirculationLending } from './helpers/auth'
import { enableFeature } from './helpers/features'

type LegacyResponse = {
  success: boolean
  message?: string
  data?: {
    id: number
    accession_number?: string
    lending?: { id: number }
  }
}

function isLendingAction(action: string) {
  return (response: Response) => {
    const params = new URLSearchParams(response.request().postData() ?? '')

    return (
      response.request().method() === 'POST' &&
      params.get('module') === 'circulation.lending' &&
      params.get('action') === action
    )
  }
}

async function legacyAction(
  page: Page,
  params: Record<string, string>,
): Promise<LegacyResponse> {
  return page.evaluate(async (payload) => {
    const schema = localStorage.getItem('biblivre.selectedSchema')
    const contextPath = window.location.pathname.split('/spa/')[0]
    const response = await fetch(`${contextPath}/`, {
      method: 'POST',
      headers: {
        'content-type': 'application/x-www-form-urlencoded;charset=UTF-8',
        ...(schema ? { 'X-Biblivre-Schema': schema } : {}),
      },
      body: new URLSearchParams({
        controller: 'json',
        ...payload,
      }).toString(),
    })

    return response.json() as Promise<LegacyResponse>
  }, params)
}

async function save(page: Page, params: Record<string, string>) {
  const response = await legacyAction(page, { action: 'save', ...params })
  expect(response.success, response.message).toBe(true)

  return response.data!
}

async function createFixtures(page: Page) {
  const name = `E2E Lending ${Date.now()}`

  const user = await save(page, {
    module: 'circulation.user',
    id: '0',
    name,
    type: '1',
    status: 'active',
  })
  const biblio = await save(page, {
    module: 'cataloging.bibliographic',
    oldId: '0',
    id: '0',
    from: 'form',
    data: JSON.stringify({ '245': [{ ind1: ' ', ind2: ' ', a: [name] }] }),
    material_type: 'book',
    database: 'main',
  })
  const holding = await save(page, {
    module: 'cataloging.holding',
    oldId: '0',
    id: '0',
    record_id: String(biblio.id),
    availability: 'available',
    from: 'holding_form',
    data: '{}',
  })

  return {
    name,
    userId: user.id,
    recordId: biblio.id,
    holdingId: holding.id,
    accessionNumber: holding.accession_number!,
  }
}

type Fixtures = Awaited<ReturnType<typeof createFixtures>>

async function deleteFixtures(page: Page, fixtures: Fixtures) {
  const remove = (module: string, id: number) =>
    legacyAction(page, { module, action: 'delete', id: String(id) })

  await remove('cataloging.holding', fixtures.holdingId)
  await remove('cataloging.bibliographic', fixtures.recordId)
  // The first delete only deactivates the user.
  await remove('circulation.user', fixtures.userId)
  await remove('circulation.user', fixtures.userId)
}

/** Runs the UI step and returns the lending id the server answered with. */
async function runLendingAction(
  page: Page,
  action: string,
  step: () => Promise<void>,
) {
  const responsePromise = page.waitForResponse(isLendingAction(action))
  await step()
  const body = (await (await responsePromise).json()) as LegacyResponse
  expect(body.success, body.message).toBe(true)

  return body.data?.lending?.id
}

test.describe('Circulation lending', () => {
  test('lends, renews, returns and undoes the return of a holding', async ({
    page,
  }) => {
    let fixtures: Fixtures | undefined
    let openLendingId: number | undefined

    await enableFeature(page, 'circulation_lending_prototype')
    await login(page)

    try {
      fixtures = await createFixtures(page)
      const { name, accessionNumber } = fixtures

      await navigateToCirculationLending(page)

      // A holding can be looked up first, but lending it needs a reader.
      const holdingSearch = page.getByRole('searchbox', {
        name: 'Buscar exemplar',
      })
      await holdingSearch.fill(accessionNumber)
      await holdingSearch.press('Enter')

      const lendButton = page.getByRole('button', { name: /^Emprestar/ })
      await expect(lendButton).toHaveAttribute('aria-disabled', 'true')

      // A search with a single match opens the reader.
      const readerSearch = page.getByRole('searchbox', {
        name: 'Buscar leitor',
      })
      await readerSearch.fill(name)
      await readerSearch.press('Enter')
      await expect(page.getByRole('heading', { name, level: 3 })).toBeVisible()
      await expect(holdingSearch).toBeFocused()

      openLendingId = await runLendingAction(page, 'lend', () =>
        lendButton.click(),
      )
      expect(openLendingId).toBeDefined()
      await expect(
        page.getByRole('button', { name: 'Imprimir recibo (1)' }),
      ).toBeEnabled()

      const readerLendings = page.getByRole('table', {
        name: 'Empréstimos em aberto do leitor',
      })
      await expect(readerLendings).toContainText(accessionNumber)

      openLendingId = await runLendingAction(page, 'renew_lending', () =>
        readerLendings.getByRole('button', { name: /^Renovar/ }).click(),
      )
      expect(openLendingId).toBeDefined()

      const returnButton = readerLendings.getByRole('button', {
        name: /^Devolver/,
      })
      await runLendingAction(page, 'return_immediate', () =>
        returnButton.click(),
      )
      await expect(
        page.getByRole('heading', { name: 'Última devolução' }),
      ).toBeFocused()
      await expect(returnButton).toBeHidden()

      await runLendingAction(page, 'undo_return', () =>
        page.getByRole('button', { name: 'Desfazer' }).click(),
      )
      await expect(returnButton).toBeVisible()

      await runLendingAction(page, 'return_immediate', () =>
        returnButton.click(),
      )
      openLendingId = undefined
      await expect(lendButton).not.toHaveAttribute('aria-disabled', 'true')
    } finally {
      if (openLendingId !== undefined) {
        await legacyAction(page, {
          module: 'circulation.lending',
          action: 'return_immediate',
          id: String(openLendingId),
        })
      }

      if (fixtures) {
        await deleteFixtures(page, fixtures)
      }
    }
  })
})
