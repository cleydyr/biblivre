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
        {isPermanent ? (
          <FormattedMessage
            defaultMessage='{hasTitle, select, true {“{title}” será excluído} other {Este registro, sem título, será excluído}} permanentemente. Esta ação não pode ser desfeita.'
            id='cataloging.delete.body.forever'
            values={{ hasTitle: hasTitle(record), title: record.title }}
          />
        ) : (
          <FormattedMessage
            defaultMessage='{hasTitle, select, true {“{title}” irá} other {Este registro, sem título, irá}} para a lixeira. Para restaurá-lo, abra a Lixeira e mova-o de volta para outra base de dados.'
            id='cataloging.delete.body.trash'
            values={{ hasTitle: hasTitle(record), title: record.title }}
          />
        )}
      </p>
    </EuiConfirmModal>
  )
}

// Untitled records exist (a title is only required from now on).
function hasTitle(record: BibliographicRecord) {
  return record.title.trim() !== ''
}

export default DeleteRecordModal
