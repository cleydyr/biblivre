import { request, type FullConfig } from '@playwright/test'

import { INITIAL_PASSWORD, PASSWORD, USERNAME } from './credentials'

/** Replaces the initial password, unless an earlier run on this database did. */
export default async function globalSetup(config: FullConfig): Promise<void> {
  const context = await request.newContext({
    baseURL: config.projects[0].use.baseURL,
  })

  const post = async (form: Record<string, string>) => {
    const response = await context.post('/', {
      form: { controller: 'json', module: 'login', ...form },
    })

    return response.json()
  }

  const login = await post({
    action: 'login',
    username: USERNAME,
    password: INITIAL_PASSWORD,
  })

  if (login.success) {
    const change = await post({
      action: 'change_password',
      current_password: INITIAL_PASSWORD,
      new_password: PASSWORD,
      repeat_password: PASSWORD,
    })

    if (!change.success) {
      throw new Error(`Could not change the password: ${JSON.stringify(change)}`)
    }
  }

  await context.dispose()
}
