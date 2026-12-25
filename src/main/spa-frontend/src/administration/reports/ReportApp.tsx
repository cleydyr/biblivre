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
import { FormattedMessage, useIntl } from 'react-intl'

import { useToasts } from '../../toasts/useToasts'

import reportMessages from './messages'
import {
  downloadReportFill,
  NotAPdfError,
  useAddReportMutation,
  useDeleteReportMutation,
  useFillReportMutation,
  useListReportsQuery,
  useUpdateReportMutation,
} from './queries'
import { getRestApiErrorMessage } from './reportApiErrors'
import ReportErrors from './ReportErrors'
import ReportFillForm from './ReportFillForm'
import { getShortTypeName } from './reportParameterLogic'
import ReportTemplateTable from './ReportTemplateTable'
import UploadReportForm from './UploadReportForm'

import type { Toast } from '@elastic/eui/src/components/toast/global_toast_list'

import type { ReportFill, ReportTemplate } from '../../generated-sources'

type Screen = 'list' | 'edit' | 'upload' | 'fill'

function buildSuccessToast(id: string, title: string): Toast {
  return { id, title, color: 'success', iconType: 'check' }
}

export default function ReportApp() {
  const [screen, setScreen] = useState('list' as Screen)
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()

  const unexpectedError = formatMessage(reportMessages.unexpectedError)

  const formatUploadParameterSummary = (report: ReportTemplate): string => {
    const parameters = (report.parameters ?? [])
      .map(
        ({ name, type }) =>
          `${name} (${getShortTypeName(type) ?? formatMessage(reportMessages.unknownType)})`,
      )
      .join(', ')

    return parameters === ''
      ? formatMessage({
          defaultMessage: 'Nenhum parâmetro detectado.',
          id: 'app.reports.toast.uploaded.no_parameters',
        })
      : formatMessage(
          {
            defaultMessage: 'Parâmetros detectados: {parameters}.',
            id: 'app.reports.toast.uploaded.parameters',
          },
          { parameters },
        )
  }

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

  const handleDownloadReportFill = useCallback(
    (fill: ReportFill) => {
      downloadRequest.current += 1
      const request = downloadRequest.current
      const isCurrent = () => request === downloadRequest.current

      setIsDownloading(true)
      setDownloadError(undefined)
      downloadReportFill(fill)
        .catch((error: unknown) =>
          (error instanceof NotAPdfError
            ? Promise.resolve(formatMessage(reportMessages.notAPdf))
            : getRestApiErrorMessage(error, unexpectedError)
          ).then((message) => {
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
    },
    [formatMessage, unexpectedError],
  )

  const handleUpdateReportSuccess = () => {
    setScreen('list')
    showToast(
      buildSuccessToast(
        'report-updated',
        formatMessage(reportMessages.updated),
      ),
    )
  }

  const handleDeleteReportSuccess = () => {
    setDeletingReport(undefined)
    showToast(
      buildSuccessToast(
        'report-deleted',
        formatMessage(reportMessages.deleted),
      ),
    )
  }

  const handleDeleteReportFailure = (error: Error) => {
    void getRestApiErrorMessage(error, unexpectedError).then((message) => {
      setErrors((current) => [...current, message])
      setDeletingReport(undefined)
    })
  }

  const handleAddReportSuccess = (report: ReportTemplate) => {
    setErrors([])
    setScreen('list')
    showToast({
      ...buildSuccessToast(
        'report-uploaded',
        formatMessage(reportMessages.uploaded),
      ),
      text: formatUploadParameterSummary(report),
    })
  }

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
      void getRestApiErrorMessage(error, unexpectedError).then((message) => {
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
        showToast(
          buildSuccessToast(
            'report-filled',
            formatMessage(reportMessages.filled),
          ),
        )
      },
      onError: (error: Error) => {
        void getRestApiErrorMessage(error, unexpectedError).then((message) => {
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
              <h2 id={screenFlyoutId}>
                <FormattedMessage
                  defaultMessage='Preencher relatório'
                  id='app.reports.flyout.fill'
                />
              </h2>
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
              <h2 id={screenFlyoutId}>
                <FormattedMessage
                  defaultMessage='Editar modelo de relatório'
                  id='app.reports.flyout.edit'
                />
              </h2>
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
          onClose={() => {
            setErrors([])
            setScreen('list')
          }}
        >
          <EuiFlyoutHeader hasBorder>
            <EuiTitle size='m'>
              <h2 id={screenFlyoutId}>
                <FormattedMessage
                  defaultMessage='Novo modelo de relatório'
                  id='app.reports.flyout.upload'
                />
              </h2>
            </EuiTitle>
          </EuiFlyoutHeader>
          <EuiFlyoutBody>
            <ReportErrors errors={errors} />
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
          description={formatMessage({
            defaultMessage: 'Crie e gere relatórios personalizados',
            id: 'app.reports.header.description',
          })}
          pageTitle={formatMessage({
            defaultMessage: 'Relatórios personalizados',
            id: 'app.reports.header.title',
          })}
          rightSideItems={[
            screen !== 'upload' && (
              <EuiButton
                fill
                onClick={() => {
                  setErrors([])
                  setScreen('upload')
                }}
              >
                <FormattedMessage
                  defaultMessage='Novo modelo'
                  id='app.reports.new'
                />
              </EuiButton>
            ),
          ]}
        />
        <EuiPageTemplate.Section>
          {/* The upload flyout covers the page, so it shows the errors itself. */}
          {screen !== 'upload' && <ReportErrors errors={errors} />}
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
          cancelButtonText={formatMessage({
            defaultMessage: 'Cancelar',
            id: 'app.reports.delete.cancel',
          })}
          confirmButtonText={formatMessage(
            {
              defaultMessage: 'Excluir {name}',
              id: 'app.reports.delete.confirm',
            },
            { name: deletingReport.name },
          )}
          title={formatMessage({
            defaultMessage: 'Excluir modelo de relatório',
            id: 'app.reports.delete.title',
          })}
          titleProps={{ id: deleteReportTitleId }}
          onCancel={() => setDeletingReport(undefined)}
          onConfirm={() => {
            deleteReport(deletingReport)
          }}
        >
          <p>
            <FormattedMessage
              defaultMessage='Você tem certeza que deseja excluir o modelo de relatório {name}?'
              id='app.reports.delete.body'
              values={{ name: deletingReport.name }}
            />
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
  const { formatMessage } = useIntl()

  const [name, setName] = useState(report?.name ?? '')

  const [description, setDescription] = useState(report?.description)

  if (report === undefined) {
    return null
  }

  return (
    <EuiForm>
      <EuiFormRow
        error={[
          formatMessage({
            defaultMessage: 'O nome do relatório é obrigatório',
            id: 'app.reports.edit.name.required',
          }),
        ]}
        isInvalid={name.length === 0}
        label={formatMessage({
          defaultMessage: 'Nome',
          id: 'app.reports.edit.name',
        })}
      >
        <EuiFieldText
          aria-required
          required
          isInvalid={name.length === 0}
          value={name}
          onChange={(e) => setName(e.target.value)}
        />
      </EuiFormRow>
      <EuiFormRow
        label={formatMessage({
          defaultMessage: 'Descrição',
          id: 'app.reports.field.description',
        })}
      >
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
        <FormattedMessage
          defaultMessage='Salvar'
          id='app.reports.edit.submit'
        />
      </EuiButton>
    </EuiForm>
  )
}
