import { expect, type Page } from '@playwright/test'

const SCHEMA_STORAGE_KEY = 'biblivre.selectedSchema'

export type ReaderLogin = { username: string; password: string }

/** Calls a JSON action with the session of the signed-in page. */
async function callLegacyAction(page: Page, params: Record<string, string>) {
  const schema = await page.evaluate(
    (storageKey) => localStorage.getItem(storageKey),
    SCHEMA_STORAGE_KEY,
  )
  const response = await page.request.post('/', {
    headers: { 'X-Biblivre-Schema': schema ?? '' },
    form: { controller: 'json', ...params },
  })
  const body = await response.json()

  expect(body.success, `${params.module}.${params.action}`).toBe(true)

  return body
}

export async function createRecord(page: Page, title: string): Promise<void> {
  await callLegacyAction(page, {
    module: 'cataloging.bibliographic',
    action: 'save',
    id: '0',
    from: 'marc',
    database: 'main',
    material_type: 'book',
    data: [
      '000 01234nam a2200277 a 4500',
      '008 150101s2015    bl            000 0 por u',
      `245 10|a ${title}`,
    ].join('\n'),
  })
}

/** Creates an authority record for a person with the given name and life dates. */
export async function createAuthority(
  page: Page,
  name: string,
  dates: string,
): Promise<void> {
  await callLegacyAction(page, {
    module: 'cataloging.authorities',
    action: 'save',
    id: '0',
    from: 'marc',
    database: 'main',
    material_type: 'authorities',
    data: ['000 00000nz  a2200000n  4500', `100 1_|a${name}|d${dates}`].join(
      '\n',
    ),
  })
}

/** Creates a reader and returns their id. */
export async function createReader(page: Page, name: string): Promise<number> {
  const { data } = await callLegacyAction(page, {
    module: 'circulation.user',
    action: 'save',
    id: '0',
    name,
    email: 'e2e@example.com',
    type: '1',
    status: 'active',
  })

  return data.id
}

/** Lets a reader sign in and manage their own reservations. */
export async function createReaderLogin(
  page: Page,
  readerId: number,
): Promise<ReaderLogin> {
  const credentials = {
    username: `e2e-${Date.now()}`,
    password: 'e2e-password',
  }

  await callLegacyAction(page, {
    module: 'administration.permissions',
    action: 'save',
    user_id: String(readerId),
    new_login: credentials.username,
    new_password: credentials.password,
    repeat_password: credentials.password,
    employee: 'false',
    'permissions[]': 'CIRCULATION_USER_RESERVATION',
  })

  return credentials
}
