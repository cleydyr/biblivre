import {
  EuiButton,
  EuiDescribedFormGroup,
  EuiFieldText,
  EuiFilePicker,
  EuiForm,
  EuiFormRow,
  EuiSpacer,
  EuiText,
  EuiTextArea,
  EuiTitle,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { useRef, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import type { ComponentRef } from 'react'

export type UploadReportFormData = {
  file: File
  title: string
  description: string
}

type UploadReportFormProps = {
  onSubmit: (form: UploadReportFormData) => void
}

const UploadReportForm = ({ onSubmit }: UploadReportFormProps) => {
  const { formatMessage } = useIntl()

  const [fileToUpload, setFileToUpload] = useState(
    undefined as File | undefined,
  )

  const [title, setTitle] = useState('')

  const [description, setDescription] = useState('')

  const filePickerRef = useRef<ComponentRef<typeof EuiFilePicker>>(null)

  const removeFilePickerId = useGeneratedHtmlId({ prefix: 'removeFilePicker' })

  return (
    <EuiForm>
      <EuiFormRow
        label={formatMessage({
          defaultMessage: 'Título',
          id: 'app.reports.field.title',
        })}
      >
        <EuiFieldText
          aria-label={formatMessage({
            defaultMessage: 'Título do relatório',
            id: 'app.reports.upload.title.label',
          })}
          name='title'
          value={title}
          onChange={(e) => setTitle(e.target.value)}
        />
      </EuiFormRow>
      <EuiFormRow
        label={formatMessage({
          defaultMessage: 'Descrição',
          id: 'app.reports.field.description',
        })}
      >
        <EuiTextArea
          aria-label={formatMessage({
            defaultMessage: 'Descrição do relatório',
            id: 'app.reports.upload.description.label',
          })}
          name='description'
          value={description}
          onChange={(e) => setDescription(e.target.value)}
        />
      </EuiFormRow>
      <EuiFormRow>
        <EuiDescribedFormGroup
          description={
            <FormattedMessage
              defaultMessage='Faça upload de um relatório personalizado no formato .jrxml do JasperReports 7 (Jaspersoft Studio 7 ou mais recente). Arquivos do JasperReports 6 são convertidos automaticamente.'
              id='app.reports.upload.description'
            />
          }
          title={
            <EuiTitle size='m'>
              <EuiText>
                <FormattedMessage
                  defaultMessage='Upload de relatório'
                  id='app.reports.upload.file.title'
                />
              </EuiText>
            </EuiTitle>
          }
        >
          <EuiFilePicker
            ref={filePickerRef}
            accept='.jrxml'
            aria-label={formatMessage({
              defaultMessage:
                'Selecionador de arquivo para upload de relatório',
              id: 'app.reports.upload.file.label',
            })}
            id={removeFilePickerId}
            initialPromptText={formatMessage({
              defaultMessage: 'Arraste e solte ou clique para fazer upload',
              id: 'app.reports.upload.file.prompt',
            })}
            multiple={false}
            onChange={(files) => {
              if (files === null) return

              setFileToUpload(files[0])
            }}
          />
          <EuiSpacer />
          {fileToUpload && (
            <EuiButton
              fill
              onClick={() => {
                onSubmit({
                  file: fileToUpload,
                  title,
                  description,
                })
              }}
            >
              <FormattedMessage
                defaultMessage='Enviar'
                id='app.reports.upload.submit'
              />
            </EuiButton>
          )}
        </EuiDescribedFormGroup>
      </EuiFormRow>
    </EuiForm>
  )
}

export default UploadReportForm
