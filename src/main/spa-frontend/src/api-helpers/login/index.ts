import { fetchJSONFromLegacyEndpoint } from '..'

import type {
  LoginResponse,
  LoginSessionResponse,
  NonSuccessfulResponse,
  SuccessfulResponse,
} from '../types'

export async function fetchLoginSession(): Promise<LoginSessionResponse> {
  const data = await fetchJSONFromLegacyEndpoint({
    module: 'login',
    action: 'session',
  })

  return data
}

export async function logoutWithLegacyEndpoint(): Promise<
  SuccessfulResponse | NonSuccessfulResponse
> {
  const data = await fetchJSONFromLegacyEndpoint({
    module: 'login',
    action: 'logout',
  })

  return data
}

export async function loginWithLegacyEndpoint({
  username,
  password,
}: {
  username: string
  password: string
}): Promise<LoginResponse | NonSuccessfulResponse> {
  const data = await fetchJSONFromLegacyEndpoint({
    module: 'login',
    action: 'login',
    username,
    password,
  })

  return data
}

export type ChangePasswordParams = {
  currentPassword: string
  newPassword: string
  repeatPassword: string
}

export async function changePasswordWithLegacyEndpoint({
  currentPassword,
  newPassword,
  repeatPassword,
}: ChangePasswordParams): Promise<SuccessfulResponse | NonSuccessfulResponse> {
  const data = await fetchJSONFromLegacyEndpoint({
    module: 'login',
    action: 'change_password',
    current_password: currentPassword,
    new_password: newPassword,
    repeat_password: repeatPassword,
  })

  return data
}
