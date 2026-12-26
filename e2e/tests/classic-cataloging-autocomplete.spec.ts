import { expect, test } from '@playwright/test'

import { login, selectedSchema } from './helpers/auth'
import { createAuthority } from './helpers/seed'

test.describe('Classic cataloging autocomplete', () => {
  test('shows suggestions as text and highlights the typed term', async ({
    page,
  }) => {
    const term = `zz${Date.now()}`
    const name = `${term} & <img src=x onerror="window.autocompleteXss=1">`

    await login(page)
    await createAuthority(page, name, '1900-1980')

    const schema = await selectedSchema(page)

    await page.goto(`/${schema}/?action=cataloging_bibliographic`)
    await page.locator('#new_record_button').click()

    const mainEntry = page.locator('#biblivre_form .subfield[data="100"]')
    const field = mainEntry.locator('input[name="a"]')

    await field.pressSequentially(term)

    const suggestion = page.locator('.ac_results li')

    await expect(suggestion).toHaveText(name)
    await expect(suggestion.locator('strong')).toHaveText(term)
    await expect(suggestion.locator('img')).toHaveCount(0)

    await suggestion.click()

    await expect(field).toHaveValue(name)
    await expect(mainEntry.locator('input[name="d"]')).toHaveValue('1900-1980')
    expect(
      await page.evaluate(() => 'autocompleteXss' in window),
    ).toBe(false)
  })
})
