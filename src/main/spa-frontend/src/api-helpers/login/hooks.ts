import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { LegacyRejectionError } from '..'

import type { ChangePasswordParams } from '.'
import {
  changePasswordWithLegacyEndpoint,
  fetchLoginSession,
  loginWithLegacyEndpoint,
  logoutWithLegacyEndpoint,
} from '.'

import type { UseMutationOptions } from '@tanstack/react-query'

import type {
  LoginResponse,
  LoginSessionResponse,
  NonSuccessfulResponse,
  SuccessfulResponse,
} from '../types'

export const AUTH_SESSION_QUERY_KEY = ['auth', 'session'] as const

export function useAuthSession() {
  return useQuery<LoginSessionResponse, NonSuccessfulResponse>({
    queryKey: AUTH_SESSION_QUERY_KEY,
    queryFn: fetchLoginSession,
    refetchOnWindowFocus: true,
    staleTime: 30_000,
  })
}

export function useLegacyLogout(
  options?: Omit<
    UseMutationOptions<SuccessfulResponse, Error, void>,
    'mutationFn'
  >,
) {
  const queryClient = useQueryClient()

  return useMutation({
    ...options,
    mutationFn: async () => {
      const data = await logoutWithLegacyEndpoint()

      if (!data.success) {
        throw new Error(data.message)
      }

      return data
    },
    onSuccess: (data, variables, onMutateResult, context) => {
      void queryClient.invalidateQueries()
      options?.onSuccess?.(data, variables, onMutateResult, context)
    },
  })
}

export function useLegacyLogin(
  options?: Omit<
    UseMutationOptions<
      LoginResponse,
      Error,
      { username: string; password: string }
    >,
    'mutationFn'
  >,
) {
  const queryClient = useQueryClient()

  return useMutation({
    ...options,
    mutationFn: async ({ username, password }) => {
      const data = await loginWithLegacyEndpoint({ username, password })

      if (!data.success) {
        throw new LegacyRejectionError(data.message)
      }

      return data
    },
    onSuccess: (data, variables, onMutateResult, context) => {
      // Known already: do not show pages the server would refuse while the
      // session is fetched again.
      queryClient.setQueryData<LoginSessionResponse>(AUTH_SESSION_QUERY_KEY, {
        success: true,
        logged: true,
        username: variables.username,
        password_change_required: data.password_change_required,
      })
      queryClient.invalidateQueries()
      options?.onSuccess?.(data, variables, onMutateResult, context)
    },
  })
}

export function useChangePassword() {
  const queryClient = useQueryClient()

  return useMutation<SuccessfulResponse, Error, ChangePasswordParams>({
    mutationFn: async (params) => {
      const data = await changePasswordWithLegacyEndpoint(params)

      if (!data.success) {
        const fieldMessages = data.errors?.flatMap(Object.values) ?? []

        throw new LegacyRejectionError(
          fieldMessages.length > 0 ? fieldMessages.join('. ') : data.message,
        )
      }

      return data
    },
    onSuccess: () => queryClient.invalidateQueries(),
  })
}
