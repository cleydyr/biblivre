import {
  EuiButton,
  EuiButtonEmpty,
  EuiCallOut,
  EuiConfirmModal,
  EuiFieldText,
  EuiFlyout,
  EuiFlyoutBody,
  EuiFlyoutHeader,
  EuiForm,
  EuiFormRow,
  EuiPageTemplate,
  EuiTitle,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { Fragment, useCallback, useRef, useState } from 'react'
import { FormattedMessage } from 'react-intl'

import { useToasts } from '../../toasts/useToasts'

import {
  downloadReportFill,
  useAddReportMutation,
  useDeleteReportMutation,
  useFillReportMutation,
  useListReportsQuery,
  useUpdateReportMutation,
} from './queries'
import { getRestApiErrorMessage } from './reportApiErrors'
import ReportFillForm from './ReportFillForm'
import { getShortTypeName } from './reportParameterLogic'
import ReportTemplateTable from './ReportTemplateTable'
import UploadReportForm from './UploadReportForm'

import type { Toast } from '@elastic/eui/src/components/toast/global_toast_list'

import type { ReportFill, ReportTemplate } from '../../generated-sources'

type Screen = 'list' | 'edit' | 'upload' | 'fill'

const TOASTS: Toast[] = [
  {
    id: 'report-deleted',
    title: 'Modelo de relatório excluído',
    color: 'success',
    iconType: 'check',
  },
  {
    id: 'report-updated',
    title: 'Modelo de relatório atualizado',
    color: 'success',
    iconType: 'check',
  },
  {
    id: 'report-uploaded',
    title: 'Modelo de relatório criado',
    color: 'success',
    iconType: 'check',
  },
  {
    id: 'report-filled',
    title: 'Relatório gerado',
    color: 'success',
    iconType: 'check',
  },
] as const

const formatUploadParameterSummary = (report: ReportTemplate): string => {
  const parameters = report.parameters ?? []

  if (parameters.length === 0) {
    return 'Nenhum parâmetro detectado.'
  }

  return `Parâmetros detectados: ${parameters
    .map(
      (parameter) => `${parameter.name} (${getShortTypeName(parameter.type)})`,
    )
    .join(', ')}.`
}

const toastsById = TOASTS.reduce(
  (acc, toast) => {
    acc[toast.id] = toast
    return acc
  },
  {} as Record<(typeof TOASTS)[number]['id'], Toast>,
)

export default function ReportApp() {
  const [screen, setScreen] = useState('list' as Screen)
  const { showToast } = useToasts()

  const [editingReport, setEditingReport] = useState(
    undefined as ReportTemplate | undefined,
  )

  const [deletingReport, setDeletingReport] = useState(
    undefined as ReportTemplate | undefined,
  )

  const [errors, setErrors] = useState([] as string[])

  const [reportTemplateToFill, setReportTemplateToFill] = useState<
    ReportTemplate | undefined
  >(undefined)

  const [reportFill, setReportFill] = useState<ReportFill | undefined>(
    undefined,
  )

  const [fillError, setFillError] = useState<string | undefined>(undefined)

  const [isDownloading, setIsDownloading] = useState(false)

  const [downloadError, setDownloadError] = useState<string | undefined>(
    undefined,
  )

  // Identifies the current download, so one that settles after the fill changed or the flyout
  // closed leaves the current state alone.
  const downloadRequest = useRef(0)

  const resetDownload = useCallback(() => {
    downloadRequest.current += 1
    setIsDownloading(false)
    setDownloadError(undefined)
  }, [])

  const handleDownloadReportFill = useCallback((fill: ReportFill) => {
    downloadRequest.current += 1
    const request = downloadRequest.current
    const isCurrent = () => request === downloadRequest.current

    setIsDownloading(true)
    setDownloadError(undefined)
    downloadReportFill(fill)
      .catch((error: unknown) =>
        getRestApiErrorMessage(error).then((message) => {
          if (isCurrent()) {
            setDownloadError(message)
          }
        }),
      )
      .finally(() => {
        if (isCurrent()) {
          setIsDownloading(false)
        }
      })
  }, [])

  const handleUpdateReportSuccess = useCallback(() => {
    setScreen('list')
    showToast(toastsById['report-updated'])
  }, [showToast])

  const handleDeleteReportSuccess = useCallback(() => {
    setDeletingReport(undefined)
    showToast(toastsById['report-deleted'])
  }, [showToast])

  const handleDeleteReportFailure = useCallback((error: Error) => {
    void getRestApiErrorMessage(error).then((message) => {
      setErrors((current) => [...current, message])
      setDeletingReport(undefined)
    })
  }, [])

  const handleAddReportSuccess = useCallback(
    (report: ReportTemplate) => {
      setScreen('list')
      showToast({
        ...toastsById['report-uploaded'],
        text: formatUploadParameterSummary(report),
      })
    },
    [showToast],
  )

  const getReportsQuery = useListReportsQuery()

  const { mutate: updateReport } = useUpdateReportMutation({
    onSuccess: handleUpdateReportSuccess,
  })

  const { mutate: deleteReport } = useDeleteReportMutation({
    onSuccess: handleDeleteReportSuccess,
    onError: handleDeleteReportFailure,
  })

  const { data: reports } = getReportsQuery

  const { mutate: addReport } = useAddReportMutation({
    onSuccess: handleAddReportSuccess,
    onError: (error: Error) => {
      void getRestApiErrorMessage(error).then((message) => {
        setErrors((current) => [...current, message])
      })
    },
  })

  const { mutate: fillReport, isPending: isFillReportPending } =
    useFillReportMutation({
      onSuccess: (fill: ReportFill) => {
        setFillError(undefined)
        resetDownload()
        setReportFill(fill)
        showToast(toastsById['report-filled'])
      },
      onError: (error: Error) => {
        void getRestApiErrorMessage(error).then((message) => {
          setFillError(message)
        })
      },
    })

  const screenFlyoutId = useGeneratedHtmlId({
    prefix: screen,
  })
  const deleteReportTitleId = useGeneratedHtmlId()

  const downloadReportFillBanner = screen === 'fill' && reportFill && (
    <EuiCallOut
      announceOnMount
      color={downloadError ? 'danger' : 'primary'}
      text={
        <Fragment>
          <p>
            <FormattedMessage
              defaultMessage='O relatório foi gerado com sucesso.'
              id='app.reports.fill.download.ready'
            />{' '}
            <EuiButtonEmpty
              flush='left'
              iconType='download'
              isLoading={isDownloading}
              size='s'
              onClick={() => handleDownloadReportFill(reportFill)}
            >
              <FormattedMessage
                defaultMessage='Baixar o relatório gerado'
                id='app.reports.fill.download.button'
              />
            </EuiButtonEmpty>
          </p>
          {downloadError && (
            <p>
              <FormattedMessage
                defaultMessage='Não foi possível baixar o relatório: {message}'
                id='app.reports.fill.download.error'
                values={{ message: downloadError }}
              />
            </p>
          )}
        </Fragment>
      }
    />
  )

  let flyout

  switch (screen) {
    case 'fill':
      flyout = reportTemplateToFill && (
        <EuiFlyout
          ownFocus
          aria-labelledby={screenFlyoutId}
          onClose={() => {
            setReportTemplateToFill(undefined)
            setReportFill(undefined)
            setFillError(undefined)
            resetDownload()
          }}
        >
          <EuiFlyoutHeader hasBorder>
            <EuiTitle size='m'>
              <h2 id={screenFlyoutId}>Preencher relatório</h2>
            </EuiTitle>
          </EuiFlyoutHeader>
          <EuiFlyoutBody banner={downloadReportFillBanner}>
            <ReportFillForm
              key={reportTemplateToFill.id}
              errorMessage={fillError}
              pending={isFillReportPending}
              report={reportTemplateToFill}
              onSubmit={fillReport}
            />
          </EuiFlyoutBody>
        </EuiFlyout>
      )
      break
    case 'edit':
      flyout = (
        <EuiFlyout
          ownFocus
          aria-labelledby={screenFlyoutId}
          onClose={() => setScreen('list')}
        >
          <EuiFlyoutHeader hasBorder>
            <EuiTitle size='m'>
              <h2 id={screenFlyoutId}>Editar modelo de relatório</h2>
            </EuiTitle>
          </EuiFlyoutHeader>
          <EuiFlyoutBody>
            <EditReportForm
              report={editingReport}
              onSubmit={(report) => {
                updateReport(report)
                setEditingReport(undefined)
                setScreen('list')
              }}
            />
          </EuiFlyoutBody>
        </EuiFlyout>
      )
      break
    case 'upload':
      flyout = (
        <EuiFlyout
          ownFocus
          aria-labelledby={screenFlyoutId}
          onClose={() => setScreen('list')}
        >
          <EuiFlyoutHeader hasBorder>
            <EuiTitle size='m'>
              <h2 id={screenFlyoutId}>Novo modelo de relatório</h2>
            </EuiTitle>
          </EuiFlyoutHeader>
          <EuiFlyoutBody>
            <UploadReportForm onSubmit={addReport} />
          </EuiFlyoutBody>
        </EuiFlyout>
      )
      break
  }

  return (
    <Fragment>
      <EuiPageTemplate>
        <EuiPageTemplate.Header
          description='Crie e gere relatórios personalizados'
          pageTitle='Relatórios personalizados'
          rightSideItems={[
            screen !== 'upload' && (
              <EuiButton fill onClick={() => setScreen('upload')}>
                Novo modelo
              </EuiButton>
            ),
          ]}
        />
        <EuiPageTemplate.Section>
          {errors.map((error) => (
            <EuiCallOut
              key={error}
              color='danger'
              iconType='error'
              text={<p>{error}</p>}
              title='Desculpe. Aconteceu um erro.'
            />
          ))}
          <ReportTemplateTable
            reports={reports ?? []}
            onDelete={(report) => {
              setDeletingReport(report)
            }}
            onEdit={(report) => {
              setEditingReport(report)
              setScreen('edit')
            }}
            onFill={(report) => {
              setReportTemplateToFill(report)
              setReportFill(undefined)
              setFillError(undefined)
              resetDownload()
              setScreen('fill')
            }}
          />
          {flyout}
        </EuiPageTemplate.Section>
      </EuiPageTemplate>
      {deletingReport && (
        <EuiConfirmModal
          aria-labelledby={deleteReportTitleId}
          buttonColor='danger'
          cancelButtonText='Cancelar'
          confirmButtonText={`Excluir ${deletingReport.name}`}
          title='Excluir modelo de relatório'
          titleProps={{ id: deleteReportTitleId }}
          onCancel={() => setDeletingReport(undefined)}
          onConfirm={() => {
            deleteReport(deletingReport)
          }}
        >
          <p>
            Você tem certeza que deseja excluir o modelo de relatório
            {` ${deletingReport.name}`}?
          </p>
        </EuiConfirmModal>
      )}
    </Fragment>
  )
}

type ReportFormProps = {
  report: ReportTemplate | undefined
  onSubmit: (report: ReportTemplate) => void
}

const EditReportForm = ({ report, onSubmit }: ReportFormProps) => {
  const [name, setName] = useState(report?.name ?? '')

  const [description, setDescription] = useState(report?.description)

  if (report === undefined) {
    return null
  }

  return (
    <EuiForm>
      <EuiFormRow
        error={['O nome do relatório é obrigatório']}
        isInvalid={name.length === 0}
        label='Nome'
      >
        <EuiFieldText
          aria-required
          required
          isInvalid={name.length === 0}
          value={name}
          onChange={(e) => setName(e.target.value)}
        />
      </EuiFormRow>
      <EuiFormRow label='Descrição'>
        <EuiFieldText
          value={description}
          onChange={(e) => setDescription(e.target.value)}
        />
      </EuiFormRow>
      <EuiButton
        fill
        onClick={() => {
          onSubmit({ ...report, name, description })
        }}
      >
        Salvar
      </EuiButton>
    </EuiForm>
  )
}
