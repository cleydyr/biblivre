import {
  EuiButton,
  EuiConfirmModal,
  EuiContextMenuItem,
  EuiContextMenuPanel,
  EuiPopover,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { Fragment, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { LegacyRejectionError } from '../api-helpers'
import { RECORD_DATABASES } from '../api-helpers/cataloging/constants'
import { useMoveBibliographicRecordsMutation } from '../api-helpers/cataloging/hooks'
import { useToasts } from '../toasts/useToasts'

import { DATABASE_LABELS } from './databases'

import type { FC } from 'react'

import type { RecordDatabase } from '../api-helpers/cataloging/types'
import type { BibliographicRecord } from '../api-helpers/search/response-types'

const MAX_LISTED_TITLES = 5

type Props = {
  selectedRecords: BibliographicRecord[]
  /** Database the records are listed in; it is not offered as a target. */
  database: RecordDatabase
  onMoved: () => void
}

const MoveRecordsButton: FC<Props> = ({
  selectedRecords,
  database,
  onMoved,
}) => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()
  const popoverId = useGeneratedHtmlId({ prefix: 'move-records' })
  const titleId = useGeneratedHtmlId({ prefix: 'move-records-title' })
  const [isPopoverOpen, setPopoverOpen] = useState(false)
  const [target, setTarget] = useState<RecordDatabase | null>(null)
  const move = useMoveBibliographicRecordsMutation()

  const count = selectedRecords.length
  // Moving out of the trash is how a record is restored; say so.
  const isRestoring = database === 'trash'
  const listedTitles = selectedRecords
    .slice(0, MAX_LISTED_TITLES)
    .map((record) => record.title.trim())
  const unlistedCount = count - listedTitles.length

  const confirm = async (destination: RecordDatabase) => {
    try {
      const response = await move.mutateAsync({
        ids: selectedRecords.map((record) => record.id),
        database: destination,
      })

      showToast({
        id: `cataloging-move-${Date.now()}`,
        title:
          response.message ??
          formatMessage({
            defaultMessage: 'Registros movidos',
            id: 'cataloging.move.success',
          }),
        color: 'success',
        iconType: 'check',
      })
      setTarget(null)
      onMoved()
    } catch (error) {
      showToast({
        id: `cataloging-move-error-${Date.now()}`,
        title:
          error instanceof LegacyRejectionError
            ? error.message
            : formatMessage({
                defaultMessage: 'Não foi possível mover os registros',
                id: 'cataloging.move.error',
              }),
        color: 'danger',
        iconType: 'error',
      })
    }
  }

  return (
    <Fragment>
      <EuiPopover
        anchorPosition='downLeft'
        aria-label={formatMessage({
          defaultMessage: 'Base de dados de destino',
          id: 'cataloging.move.destination',
        })}
        button={
          <EuiButton
            iconSide='right'
            iconType='chevronSingleDown'
            size='s'
            onClick={() => setPopoverOpen((open) => !open)}
          >
            {isRestoring ? (
              <FormattedMessage
                defaultMessage='Restaurar {count, plural, one {# registro} other {# registros}} para…'
                id='cataloging.restore.button'
                values={{ count }}
              />
            ) : (
              <FormattedMessage
                defaultMessage='Mover {count, plural, one {# registro} other {# registros}} para…'
                id='cataloging.move.button'
                values={{ count }}
              />
            )}
          </EuiButton>
        }
        closePopover={() => setPopoverOpen(false)}
        id={popoverId}
        isOpen={isPopoverOpen}
        panelPaddingSize='none'
      >
        <EuiContextMenuPanel
          items={RECORD_DATABASES.filter(
            (destination) => destination !== database,
          ).map((destination) => (
            <EuiContextMenuItem
              key={destination}
              icon={destination === 'trash' ? 'trash' : 'database'}
              onClick={() => {
                setPopoverOpen(false)
                setTarget(destination)
              }}
            >
              {DATABASE_LABELS[destination]}
            </EuiContextMenuItem>
          ))}
        />
      </EuiPopover>
      {target && (
        <EuiConfirmModal
          aria-labelledby={titleId}
          buttonColor={target === 'trash' ? 'danger' : 'primary'}
          cancelButtonText={formatMessage({
            defaultMessage: 'Cancelar',
            id: 'cataloging.move.cancel',
          })}
          confirmButtonText={
            isRestoring ? (
              <FormattedMessage
                defaultMessage='Restaurar para {database}'
                id='cataloging.restore.confirm'
                values={{ database: DATABASE_LABELS[target] }}
              />
            ) : (
              <FormattedMessage
                defaultMessage='Mover para {database}'
                id='cataloging.move.confirm'
                values={{ database: DATABASE_LABELS[target] }}
              />
            )
          }
          isLoading={move.isPending}
          title={
            isRestoring
              ? formatMessage({
                  defaultMessage: 'Restaurar registros',
                  id: 'cataloging.restore.title',
                })
              : formatMessage({
                  defaultMessage: 'Mover registros',
                  id: 'cataloging.move.title',
                })
          }
          titleProps={{ id: titleId }}
          onCancel={() => setTarget(null)}
          onConfirm={() => confirm(target)}
        >
          <p>
            {isRestoring ? (
              <FormattedMessage
                defaultMessage='Restaurar {count, plural, one {# registro} other {# registros}} para a base de dados {database}?'
                id='cataloging.restore.question'
                values={{ count, database: <b>{DATABASE_LABELS[target]}</b> }}
              />
            ) : (
              <FormattedMessage
                defaultMessage='Mover {count, plural, one {# registro} other {# registros}} para a base de dados {database}?'
                id='cataloging.move.question'
                values={{ count, database: <b>{DATABASE_LABELS[target]}</b> }}
              />
            )}
          </p>
          {/* Naming the records lets the cataloguer catch a wrong selection. */}
          <ul>
            {listedTitles.map((title, index) => (
              // Titles can repeat and be empty; position is the key.
              <li key={index}>
                {title || (
                  <FormattedMessage
                    defaultMessage='(sem título)'
                    id='cataloging.move.untitled'
                  />
                )}
              </li>
            ))}
            {unlistedCount > 0 && (
              <li>
                <FormattedMessage
                  defaultMessage='e mais {count, plural, one {# registro} other {# registros}}'
                  id='cataloging.move.more'
                  values={{ count: unlistedCount }}
                />
              </li>
            )}
          </ul>
        </EuiConfirmModal>
      )}
    </Fragment>
  )
}

export default MoveRecordsButton
