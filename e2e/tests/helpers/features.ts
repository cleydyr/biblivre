import type { Page } from '@playwright/test'

const FLAGSMITH_API_URL = 'https://flagsmith.e2e.invalid/api/v1/'

/**
 * Turns SPA features on without a Flagsmith server: overrides the settings the
 * served page carries and answers the flags request here. Call it before the
 * first navigation.
 */
export async function enableFeatures(
  page: Page,
  names: string[],
): Promise<void> {
  await page.addInitScript((apiUrl) => {
    const settings = {
      __FLAGSMITH_ENVIRONMENT_KEY__: 'e2e',
      __FLAGSMITH_API_URL__: apiUrl,
    }

    for (const [key, value] of Object.entries(settings)) {
      // The page assigns its own (empty) values later; ignore them.
      Object.defineProperty(globalThis, key, {
        get: () => value,
        set: () => undefined,
      })
    }
  }, FLAGSMITH_API_URL)

  await page.route(`${FLAGSMITH_API_URL}**`, (route) =>
    route.fulfill({
      headers: { 'access-control-allow-origin': '*' },
      json: names.map((name) => ({
        enabled: true,
        feature: { id: 1, name, type: 'STANDARD' },
        feature_state_value: null,
      })),
    }),
  )
}
