import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { BIBLIVRE_ENDPOINT } from '../../api-helpers/constants'
import { defaultRestApiFetchOptions } from '../../api-helpers/rest-api'
import { getStoredSchema } from '../../api-helpers/schema/storage'
import {
  Configuration,
  ReportFillApi,
  ReportTemplateApi,
} from '../../generated-sources'

import type {
  ReportFill,
  ReportFillRequest,
  ReportTemplate,
} from '../../generated-sources'

import type { UploadReportFormData } from './UploadReportForm'

const LIST_REPORTS = 'listReports'

function baseEndpointPath() {
  return `${BIBLIVRE_ENDPOINT}/api/v2`
}

type UseMutationOptions<TVariables, TData, TError = Error> = Parameters<
  typeof useMutation<TData, TError, TVariables, unknown>
>[0]

export const useFillReportMutation = (
  options: UseMutationOptions<ReportFillRequest, ReportFill> = {},
) => {
  const queryClient = useQueryClient()

  const apiConfiguration = new Configuration({
    basePath: baseEndpointPath(),
  })

  const api = new ReportFillApi(apiConfiguration)

  return useMutation({
    ...options,
    mutationFn: (request: ReportFillRequest) => {
      if (!getStoredSchema()) {
        return Promise.reject(
          new Error('Selecione uma biblioteca antes de gerar o relatório.'),
        )
      }

      return api.createReportFill(
        {
          reportFillRequest: {
            reportTemplateId: request.reportTemplateId,
            parameters: request.parameters,
          },
        },
        defaultRestApiFetchOptions,
      )
    },
    onSuccess: (data, variables, onMutateResult, context) => {
      queryClient.invalidateQueries({ queryKey: [LIST_REPORTS] })
      options.onSuccess?.(data, variables, onMutateResult, context)
    },
  })
}

/**
 * Downloads a generated report through the authorized REST endpoint (it needs the
 * library header and session, so a plain link cannot fetch it) and saves it.
 */
export async function downloadReportFill(reportFill: ReportFill) {
  const api = new ReportFillApi(
    new Configuration({
      basePath: baseEndpointPath(),
    }),
  )

  const pdf = await api.downloadReportFill(
    { reportFillId: reportFill.id },
    async (context) => {
      const init = await defaultRestApiFetchOptions(context)

      return {
        ...init,
        headers: { ...init.headers, Accept: 'application/pdf' },
      }
    },
  )

  // An expired session answers with the login page, successfully: do not save it as the PDF.
  if (!pdf.type.startsWith('application/pdf')) {
    throw new Error(
      'o servidor não enviou um PDF. Sua sessão pode ter expirado: entre novamente e tente outra vez.',
    )
  }

  const url = URL.createObjectURL(pdf)

  try {
    const link = document.createElement('a')
    link.href = url
    link.download = `relatorio-${reportFill.id}.pdf`
    document.body.appendChild(link)
    link.click()
    link.remove()
  } finally {
    URL.revokeObjectURL(url)
  }
}

const useUpdateReportMutation = (
  options: UseMutationOptions<ReportTemplate, ReportTemplate> = {},
) => {
  const queryClient = useQueryClient()

  const apiConfiguration = new Configuration({
    basePath: baseEndpointPath(),
  })

  const api = new ReportTemplateApi(apiConfiguration)

  return useMutation({
    ...options,
    mutationFn: (reportTemplate: ReportTemplate) =>
      api.updateReport(
        {
          reportTemplateId: reportTemplate.id,
          reportTemplate,
        },
        defaultRestApiFetchOptions,
      ),
    onSuccess: (data, variables, onMutateResult, context) => {
      queryClient.invalidateQueries({ queryKey: [LIST_REPORTS] })
      options.onSuccess?.(data, variables, onMutateResult, context)
    },
  })
}

const useDeleteReportMutation = (
  options: UseMutationOptions<ReportTemplate, void> = {},
) => {
  const queryClient = useQueryClient()

  const apiConfiguration = new Configuration({
    basePath: baseEndpointPath(),
  })

  const api = new ReportTemplateApi(apiConfiguration)

  return useMutation({
    ...options,
    mutationFn: (report: ReportTemplate) =>
      api.deleteReport(
        {
          reportTemplateId: report.id,
        },
        defaultRestApiFetchOptions,
      ),
    onSuccess: (data, variables, onMutateResult, context) => {
      queryClient.invalidateQueries({ queryKey: [LIST_REPORTS] })
      options.onSuccess?.(data, variables, onMutateResult, context)
    },
  })
}

const useListReportsQuery = () => {
  const apiConfiguration = new Configuration({
    basePath: baseEndpointPath(),
  })

  const api = new ReportTemplateApi(apiConfiguration)

  return useQuery({
    queryKey: [LIST_REPORTS],
    queryFn: () => api.getReportTemplates(defaultRestApiFetchOptions),
  })
}

const useAddReportMutation = (
  options: UseMutationOptions<UploadReportFormData, ReportTemplate> = {},
) => {
  const queryClient = useQueryClient()

  const apiConfiguration = new Configuration({
    basePath: baseEndpointPath(),
  })

  const api = new ReportTemplateApi(apiConfiguration)

  return useMutation({
    ...options,
    mutationFn: ({ title, description, file }: UploadReportFormData) => {
      if (!getStoredSchema()) {
        return Promise.reject(
          new Error(
            'Selecione uma biblioteca antes de enviar o modelo de relatório.',
          ),
        )
      }

      return api.compileReportTemplate(
        {
          name: title,
          description,
          file,
        },
        defaultRestApiFetchOptions,
      )
    },
    onSuccess: (data, variables, onMutateResult, context) => {
      queryClient.invalidateQueries({ queryKey: [LIST_REPORTS] })
      options.onSuccess?.(data, variables, onMutateResult, context)
    },
  })
}

export {
  useAddReportMutation,
  useDeleteReportMutation,
  useListReportsQuery,
  useUpdateReportMutation,
}
