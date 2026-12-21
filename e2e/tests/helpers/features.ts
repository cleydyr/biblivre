import type { Page } from '@playwright/test'

/**
 * Turns a Flagsmith feature on for this page only. The e2e server has no
 * Flagsmith environment, so the key is injected and the API answered here.
 */
export async function enableFeature(page: Page, name: string): Promise<void> {
  const apiUrl = 'https://flagsmith.e2e.invalid/api/v1/'

  await page.addInitScript((url) => {
    // Read-only, so the values in the served page do not replace these.
    Object.defineProperty(globalThis, '__FLAGSMITH_ENVIRONMENT_KEY__', {
      get: () => 'e2e',
      set: () => undefined,
    })
    Object.defineProperty(globalThis, '__FLAGSMITH_API_URL__', {
      get: () => url,
      set: () => undefined,
    })
  }, apiUrl)

  await page.route(`${apiUrl}**`, (route) =>
    route.fulfill({
      headers: {
        'access-control-allow-origin': '*',
        'access-control-allow-headers': '*',
      },
      json: [
        {
          id: 1,
          enabled: true,
          feature_state_value: null,
          feature: { id: 1, name, type: 'STANDARD' },
        },
      ],
    }),
  )
}
