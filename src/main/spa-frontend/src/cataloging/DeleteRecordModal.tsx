import { EuiConfirmModal, useGeneratedHtmlId } from '@elastic/eui'
import { FormattedMessage, useIntl } from 'react-intl'

import { LegacyRejectionError } from '../api-helpers'
import { useDeleteBibliographicRecordMutation } from '../api-helpers/cataloging/hooks'
import { useToasts } from '../toasts/useToasts'

import type { FC } from 'react'

import type { RecordDatabase } from '../api-helpers/cataloging/types'
import type { BibliographicRecord } from '../api-helpers/search/response-types'

type Props = {
  record: BibliographicRecord
  /** Database the record is listed in; deleting from the trash is final. */
  database: RecordDatabase
  onClose: () => void
}

const DeleteRecordModal: FC<Props> = ({ record, database, onClose }) => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()
  const titleId = useGeneratedHtmlId({ prefix: 'delete-record' })
  const deleteRecord = useDeleteBibliographicRecordMutation()
  const isPermanent = database === 'trash'

  const confirm = async () => {
    try {
      const response = await deleteRecord.mutateAsync({
        id: record.id,
        database,
      })

      showToast({
        id: `cataloging-delete-${record.id}-${Date.now()}`,
        title:
          response.message ??
          formatMessage({
            defaultMessage: 'Registro excluído',
            id: 'cataloging.delete.success',
          }),
        color: 'success',
        iconType: 'check',
      })
      onClose()
    } catch (error) {
      showToast({
        id: `cataloging-delete-error-${record.id}-${Date.now()}`,
        title:
          error instanceof LegacyRejectionError
            ? error.message
            : formatMessage({
                defaultMessage: 'Não foi possível excluir o registro',
                id: 'cataloging.delete.error',
              }),
        color: 'danger',
        iconType: 'error',
      })
    }
  }

  return (
    <EuiConfirmModal
      aria-labelledby={titleId}
      buttonColor='danger'
      cancelButtonText={formatMessage({
        defaultMessage: 'Cancelar',
        id: 'cataloging.delete.cancel',
      })}
      confirmButtonText={
        isPermanent
          ? formatMessage({
              defaultMessage: 'Excluir permanentemente',
              id: 'cataloging.delete.confirm.forever',
            })
          : formatMessage({
              defaultMessage: 'Mover para a lixeira',
              id: 'cataloging.delete.confirm.trash',
            })
      }
      defaultFocusedButton='cancel'
      isLoading={deleteRecord.isPending}
      title={formatMessage({
        defaultMessage: 'Excluir registro bibliográfico',
        id: 'cataloging.delete.title',
      })}
      titleProps={{ id: titleId }}
      onCancel={onClose}
      onConfirm={confirm}
    >
      <p>
        <FormattedMessage
          defaultMessage='Você realmente deseja excluir “{title}”?'
          id='cataloging.delete.question'
          values={{ title: record.title }}
        />
      </p>
      <p>
        {isPermanent ? (
          <FormattedMessage
            defaultMessage='Ele será excluído permanentemente do sistema e não poderá ser recuperado.'
            id='cataloging.delete.body.forever'
          />
        ) : (
          <FormattedMessage
            defaultMessage='Ele será movido para a lixeira, de onde pode ser restaurado.'
            id='cataloging.delete.body.trash'
          />
        )}
      </p>
    </EuiConfirmModal>
  )
}

export default DeleteRecordModal
