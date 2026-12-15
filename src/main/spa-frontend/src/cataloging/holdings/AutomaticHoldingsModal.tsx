import {
  EuiButton,
  EuiButtonEmpty,
  EuiFieldNumber,
  EuiFieldText,
  EuiForm,
  EuiFormRow,
  EuiModal,
  EuiModalBody,
  EuiModalFooter,
  EuiModalHeader,
  EuiModalHeaderTitle,
  EuiRadioGroup,
  EuiText,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { LegacyRejectionError } from '../../api-helpers'
import { useCreateAutomaticHoldingsMutation } from '../../api-helpers/holding/hooks'
import { useToasts } from '../../toasts/useToasts'

import type { FC, FormEvent } from 'react'

import type { RecordDatabase } from '../../api-helpers/cataloging/types'
import type { AutomaticHoldingPayload } from '../../api-helpers/holding/types'

/**
 * `single`: one volume, no volume in the location; `number`: every copy is
 * the given volume; `count`: copies of volumes 1 to the given count.
 */
type VolumeMode = 'single' | 'number' | 'count'

type Props = {
  recordId: number
  database: RecordDatabase
  onClose: () => void
}

/**
 * Generates several holdings at once, taking the shelf location from the
 * record and writing the acquisition details to each copy.
 */
const AutomaticHoldingsModal: FC<Props> = ({ recordId, database, onClose }) => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()
  const titleId = useGeneratedHtmlId({ prefix: 'automatic-holdings' })
  const formId = useGeneratedHtmlId({ prefix: 'automatic-holdings-form' })
  const volumeGroupName = useGeneratedHtmlId({ prefix: 'volumes' })
  const create = useCreateAutomaticHoldingsMutation()

  const [copies, setCopies] = useState('1')
  const [volumeMode, setVolumeMode] = useState<VolumeMode>('single')
  const [volume, setVolume] = useState('')
  const [library, setLibrary] = useState('')
  const [acquisitionType, setAcquisitionType] = useState('')
  const [acquisitionDate, setAcquisitionDate] = useState('')
  const [isSubmitted, setSubmitted] = useState(false)

  const copiesNumber = toPositiveInteger(copies)
  const volumeNumber = toPositiveInteger(volume)
  const isCopiesInvalid = copiesNumber === undefined
  const isVolumeInvalid = volumeMode !== 'single' && volumeNumber === undefined
  const total =
    (copiesNumber ?? 0) * (volumeMode === 'count' ? (volumeNumber ?? 0) : 1)

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    setSubmitted(true)

    if (copiesNumber === undefined || isVolumeInvalid) {
      return
    }

    const payload: AutomaticHoldingPayload = {
      recordId,
      database,
      holdingCount: copiesNumber,
      ...(volumeMode === 'number' && { volumeNumber }),
      ...(volumeMode === 'count' && { volumeCount: volumeNumber }),
      library: library.trim(),
      acquisitionType: acquisitionType.trim(),
      acquisitionDate: acquisitionDate.trim(),
    }

    try {
      const holdings = await create.mutateAsync(payload)

      showToast({
        id: `automatic-holdings-${recordId}-${Date.now()}`,
        title: formatMessage(
          {
            defaultMessage:
              '{count, plural, one {# exemplar gerado} other {# exemplares gerados}}',
            id: 'cataloging.holdings.generate.success',
          },
          { count: holdings.length },
        ),
        color: 'success',
        iconType: 'check',
      })
      onClose()
    } catch (error) {
      showToast({
        id: `automatic-holdings-error-${recordId}-${Date.now()}`,
        title: formatMessage({
          defaultMessage: 'Não foi possível gerar os exemplares',
          id: 'cataloging.holdings.generate.error',
        }),
        text: error instanceof LegacyRejectionError ? error.message : undefined,
        color: 'danger',
        iconType: 'error',
      })
    }
  }

  return (
    <EuiModal aria-labelledby={titleId} onClose={onClose}>
      <EuiModalHeader>
        <EuiModalHeaderTitle id={titleId}>
          <FormattedMessage
            defaultMessage='Gerar exemplares'
            id='cataloging.holdings.generate'
          />
        </EuiModalHeaderTitle>
      </EuiModalHeader>
      <EuiModalBody>
        <EuiText color='subdued' size='s'>
          <p>
            <FormattedMessage
              defaultMessage='Cada exemplar recebe um tombo patrimonial e a localização do registro. Os dados de aquisição são gravados em todos eles.'
              id='cataloging.holdings.generate.help'
            />
          </p>
        </EuiText>
        <EuiForm
          component='form'
          css={{ marginBlockStart: 16 }}
          id={formId}
          onSubmit={submit}
        >
          <EuiFormRow
            error={formatMessage({
              defaultMessage: 'Informe um número inteiro maior que zero.',
              id: 'cataloging.holdings.generate.positive',
            })}
            isInvalid={isSubmitted && isCopiesInvalid}
            label={formatMessage({
              defaultMessage: 'Exemplares de cada volume',
              id: 'cataloging.holdings.generate.copies',
            })}
          >
            <EuiFieldNumber
              isInvalid={isSubmitted && isCopiesInvalid}
              min={1}
              value={copies}
              onChange={(event) => setCopies(event.target.value)}
            />
          </EuiFormRow>
          <EuiFormRow
            label={formatMessage({
              defaultMessage: 'Volumes',
              id: 'cataloging.holdings.generate.volumes',
            })}
          >
            <EuiRadioGroup
              idSelected={volumeMode}
              name={volumeGroupName}
              options={[
                {
                  id: 'single',
                  label: formatMessage({
                    defaultMessage: 'Obra em um volume',
                    id: 'cataloging.holdings.generate.volumes.single',
                  }),
                },
                {
                  id: 'number',
                  label: formatMessage({
                    defaultMessage: 'Um volume específico da obra',
                    id: 'cataloging.holdings.generate.volumes.number',
                  }),
                },
                {
                  id: 'count',
                  label: formatMessage({
                    defaultMessage: 'Todos os volumes, do 1 ao último',
                    id: 'cataloging.holdings.generate.volumes.count',
                  }),
                },
              ]}
              onChange={(id) => setVolumeMode(id as VolumeMode)}
            />
          </EuiFormRow>
          {volumeMode !== 'single' && (
            <EuiFormRow
              error={formatMessage({
                defaultMessage: 'Informe um número inteiro maior que zero.',
                id: 'cataloging.holdings.generate.positive',
              })}
              isInvalid={isSubmitted && isVolumeInvalid}
              label={
                volumeMode === 'number'
                  ? formatMessage({
                      defaultMessage: 'Número do volume',
                      id: 'cataloging.holdings.generate.volume_number',
                    })
                  : formatMessage({
                      defaultMessage: 'Quantidade de volumes',
                      id: 'cataloging.holdings.generate.volume_count',
                    })
              }
            >
              <EuiFieldNumber
                isInvalid={isSubmitted && isVolumeInvalid}
                min={1}
                value={volume}
                onChange={(event) => setVolume(event.target.value)}
              />
            </EuiFormRow>
          )}
          <EuiFormRow
            label={formatMessage({
              defaultMessage: 'Biblioteca depositária',
              id: 'cataloging.holdings.generate.library',
            })}
          >
            <EuiFieldText
              value={library}
              onChange={(event) => setLibrary(event.target.value)}
            />
          </EuiFormRow>
          <EuiFormRow
            helpText={formatMessage({
              defaultMessage: 'Por exemplo: compra, doação, permuta.',
              id: 'cataloging.holdings.generate.acquisition_type.help',
            })}
            label={formatMessage({
              defaultMessage: 'Tipo de aquisição',
              id: 'cataloging.holdings.generate.acquisition_type',
            })}
          >
            <EuiFieldText
              value={acquisitionType}
              onChange={(event) => setAcquisitionType(event.target.value)}
            />
          </EuiFormRow>
          <EuiFormRow
            label={formatMessage({
              defaultMessage: 'Data de aquisição',
              id: 'cataloging.holdings.generate.acquisition_date',
            })}
          >
            <EuiFieldText
              placeholder={formatMessage({
                defaultMessage: 'dd/mm/aaaa',
                id: 'cataloging.holdings.generate.acquisition_date.placeholder',
              })}
              value={acquisitionDate}
              onChange={(event) => setAcquisitionDate(event.target.value)}
            />
          </EuiFormRow>
        </EuiForm>
      </EuiModalBody>
      <EuiModalFooter>
        <EuiButtonEmpty onClick={onClose}>
          <FormattedMessage
            defaultMessage='Cancelar'
            id='cataloging.delete.cancel'
          />
        </EuiButtonEmpty>
        <EuiButton
          fill
          form={formId}
          isLoading={create.isPending}
          type='submit'
        >
          {total > 0 ? (
            <FormattedMessage
              defaultMessage='{count, plural, one {Gerar # exemplar} other {Gerar # exemplares}}'
              id='cataloging.holdings.generate.submit.count'
              values={{ count: total }}
            />
          ) : (
            <FormattedMessage
              defaultMessage='Gerar exemplares'
              id='cataloging.holdings.generate'
            />
          )}
        </EuiButton>
      </EuiModalFooter>
    </EuiModal>
  )
}

function toPositiveInteger(value: string): number | undefined {
  const number = Number(value)

  return Number.isInteger(number) && number > 0 ? number : undefined
}

export default AutomaticHoldingsModal
