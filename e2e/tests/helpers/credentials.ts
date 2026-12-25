export const USERNAME = process.env.BIBLIVRE_USERNAME ?? 'admin'
export const PASSWORD = process.env.BIBLIVRE_PASSWORD ?? 'e2e-password'

/** Set in docker-compose.e2e.yml. The server only lets it be changed. */
export const INITIAL_PASSWORD =
  process.env.BIBLIVRE_INITIAL_ADMIN_PASSWORD || 'e2e-initial-password'
