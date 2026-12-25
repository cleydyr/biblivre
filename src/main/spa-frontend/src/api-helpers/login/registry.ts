import type { ParametrizedLegacyEndpointPayload } from '../types'

type LoginParametrizedLegacyEndpointPayload =
  | ParametrizedLegacyEndpointPayload<'login', 'login', 'username' | 'password'>
  | ParametrizedLegacyEndpointPayload<'login', 'session'>
  | ParametrizedLegacyEndpointPayload<'login', 'logout'>
  | ParametrizedLegacyEndpointPayload<
      'login',
      'change_password',
      'current_password' | 'new_password' | 'repeat_password'
    >

declare module '../../registry' {
  interface ParametrizedLegacyEndpointPayloadRegistry {
    LoginParametrizedLegacyEndpointPayload: LoginParametrizedLegacyEndpointPayload
  }
}
