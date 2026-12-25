import {
  EuiBadge,
  EuiBasicTable,
  EuiButton,
  EuiCallOut,
  EuiConfirmModal,
  EuiEmptyPrompt,
  EuiFlexGroup,
  EuiFlexItem,
  EuiStat,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { Fragment, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { LegacyRejectionError } from '../../api-helpers'
import {
  useDeleteHoldingMutation,
  useHoldings,
} from '../../api-helpers/holding/hooks'
import LoadingState from '../../components/LoadingState'
import { useLegacyTranslator } from '../../legacy_translations/context'
import { useToasts } from '../../toasts/useToasts'

import AutomaticHoldingsModal from './AutomaticHoldingsModal'
import HoldingEditor from './HoldingEditor'
import { availabilityLabel, holdingLocation } from './labels'

import type { EuiBasicTableColumn } from '@elastic/eui'
import type { FC, ReactNode } from 'react'

import type { RecordDatabase } from '../../api-helpers/cataloging/types'
import type {
  Holding,
  OpenResult,
} from '../../api-helpers/search/response-types'

/** `holding` undefined adds a new holding. */
type EditorState = { holding?: Holding } | null

type Props = {
  record: OpenResult
  database: RecordDatabase
  /** Called with `true` while a holding has unsaved edits. */
  onEdit: (isDirty: boolean) => void
}

/** The holdings (copies) of a bibliographic record. */
const HoldingsPanel: FC<Props> = ({ record, database, onEdit }) => {
  const { formatMessage } = useIntl()
  const translator = useLegacyTranslator()
  const { showToast } = useToasts()
  const holdings = useHoldings(record.id)
  const deleteHolding = useDeleteHoldingMutation()
  const deleteTitleId = useGeneratedHtmlId({ prefix: 'delete-holding' })

  const [editor, setEditor] = useState<EditorState>(null)
  const [holdingToDelete, setHoldingToDelete] = useState<Holding | null>(null)
  const [isGenerating, setGenerating] = useState(false)

  const closeEditor = () => {
    onEdit(false)
    setEditor(null)
  }

  if (editor) {
    return (
      <HoldingEditor
        database={database}
        holding={editor.holding}
        recordId={record.id}
        onCancel={closeEditor}
        onEdit={onEdit}
        onSaved={closeEditor}
      />
    )
  }

  if (holdings.isError) {
    return (
      <EuiCallOut
        announceOnMount
        actionProps={{
          primary: {
            children: formatMessage({
              defaultMessage: 'Tentar novamente',
              id: 'cataloging.editor.load_error.retry',
            }),
            iconType: 'refresh',
            isLoading: holdings.isFetching,
            onClick: () => holdings.refetch(),
          },
        }}
        color='danger'
        iconType='error'
        title={formatMessage({
          defaultMessage: 'Não foi possível carregar os exemplares',
          id: 'cataloging.holdings.load_error',
        })}
      />
    )
  }

  if (!holdings.isSuccess) {
    return <LoadingState />
  }

  const list = holdings.data
  const availableCount = list.filter(
    ({ availability }) => availability === 'available',
  ).length

  const confirmDelete = async (holding: Holding) => {
    try {
      const response = await deleteHolding.mutateAsync(holding.id)

      showToast({
        id: `holding-delete-${holding.id}-${Date.now()}`,
        title:
          response.message ??
          formatMessage({
            defaultMessage: 'Exemplar excluído',
            id: 'cataloging.holdings.delete.success',
          }),
        color: 'success',
        iconType: 'check',
      })
    } catch (error) {
      showToast({
        id: `holding-delete-error-${holding.id}-${Date.now()}`,
        title:
          error instanceof LegacyRejectionError
            ? error.message
            : formatMessage({
                defaultMessage: 'Não foi possível excluir o exemplar',
                id: 'cataloging.holdings.delete.error',
              }),
        color: 'danger',
        iconType: 'error',
      })
    } finally {
      setHoldingToDelete(null)
    }
  }

  const columns: Array<EuiBasicTableColumn<Holding>> = [
    {
      field: 'accession_number',
      name: formatMessage({
        defaultMessage: 'Tombo patrimonial',
        id: 'cataloging.holdings.column.accession_number',
      }),
    },
    {
      field: 'availability',
      name: availabilityLabel(translator),
      render: (availability: Holding['availability']) => (
        <EuiBadge color={availability === 'available' ? 'success' : 'default'}>
          {availabilityLabel(translator, availability)}
        </EuiBadge>
      ),
    },
    {
      name: formatMessage({
        defaultMessage: 'Número de chamada',
        id: 'cataloging.holdings.column.location',
      }),
      render: (holding: Holding) => holdingLocation(holding),
    },
    {
      name: formatMessage({
        defaultMessage: 'Ações',
        id: 'cataloging.holdings.column.actions',
      }),
      actions: [
        {
          // The name labels the icon button, so it says which holding.
          name: (holding) =>
            formatMessage(
              {
                defaultMessage: 'Editar o exemplar {accessionNumber}',
                id: 'cataloging.holdings.actions.edit.label',
              },
              { accessionNumber: holding.accession_number },
            ),
          description: formatMessage({
            defaultMessage: 'Editar exemplar',
            id: 'cataloging.holdings.actions.edit',
          }),
          icon: 'pencil',
          type: 'icon',
          isPrimary: true,
          onClick: (holding) => setEditor({ holding }),
        },
        {
          // The name labels the icon button, so it says which holding.
          name: (holding) =>
            formatMessage(
              {
                defaultMessage: 'Excluir o exemplar {accessionNumber}',
                id: 'cataloging.holdings.actions.delete.label',
              },
              { accessionNumber: holding.accession_number },
            ),
          description: formatMessage({
            defaultMessage: 'Excluir exemplar',
            id: 'cataloging.holdings.actions.delete',
          }),
          icon: 'trash',
          type: 'icon',
          color: 'danger',
          onClick: setHoldingToDelete,
        },
      ],
    },
  ]

  const newHoldingButton = (
    <EuiButton fill iconType='plusCircle' onClick={() => setEditor({})}>
      <FormattedMessage
        defaultMessage='Novo exemplar'
        id='cataloging.holdings.new'
      />
    </EuiButton>
  )

  // Generated copies are numbered from "ex. 1", so generating is offered
  // only before the record has any holding, as in the legacy screen.
  const generateButton = (
    <EuiButton iconType='document' onClick={() => setGenerating(true)}>
      <FormattedMessage
        defaultMessage='Gerar exemplares'
        id='cataloging.holdings.generate'
      />
    </EuiButton>
  )

  let content: ReactNode

  if (list.length === 0) {
    content = (
      <EuiEmptyPrompt
        actions={[
          <span key='generate'>{generateButton}</span>,
          <span key='new'>{newHoldingButton}</span>,
        ]}
        body={
          <p>
            <FormattedMessage
              defaultMessage='Cadastre os exemplares que a biblioteca tem desta obra para que possam ser emprestados. Para vários exemplares de uma vez, use “Gerar exemplares”.'
              id='cataloging.holdings.empty.body'
            />
          </p>
        }
        iconType='document'
        title={
          <h3>
            <FormattedMessage
              defaultMessage='Nenhum exemplar cadastrado'
              id='cataloging.holdings.empty'
            />
          </h3>
        }
        titleSize='xs'
      />
    )
  } else {
    content = (
      <EuiFlexGroup direction='column' gutterSize='m'>
        <EuiFlexGroup
          wrap
          alignItems='center'
          justifyContent='spaceBetween'
          responsive={false}
        >
          <EuiFlexItem grow={false}>
            <EuiFlexGroup wrap gutterSize='l' responsive={false}>
              <HoldingStat
                description={formatMessage({
                  defaultMessage: 'Exemplares',
                  id: 'cataloging.holdings.stat.total',
                })}
                value={list.length}
              />
              <HoldingStat
                description={formatMessage({
                  defaultMessage: 'Disponíveis',
                  id: 'cataloging.holdings.stat.available',
                })}
                value={availableCount}
              />
              <HoldingStat
                description={formatMessage({
                  defaultMessage: 'Emprestados',
                  id: 'cataloging.holdings.stat.lent',
                })}
                value={record.holdings_lent}
              />
              <HoldingStat
                description={formatMessage({
                  defaultMessage: 'Reservados',
                  id: 'cataloging.holdings.stat.reserved',
                })}
                value={record.holdings_reserved}
              />
            </EuiFlexGroup>
          </EuiFlexItem>
          <EuiFlexItem grow={false}>{newHoldingButton}</EuiFlexItem>
        </EuiFlexGroup>
        <EuiBasicTable
          columns={columns}
          itemId='id'
          items={list}
          tableCaption={formatMessage({
            defaultMessage: 'Exemplares do registro',
            id: 'cataloging.holdings.table.caption',
          })}
        />
      </EuiFlexGroup>
    )
  }

  return (
    <Fragment>
      {content}
      {isGenerating && (
        <AutomaticHoldingsModal
          database={database}
          recordId={record.id}
          onClose={() => setGenerating(false)}
        />
      )}
      {holdingToDelete && (
        <EuiConfirmModal
          aria-labelledby={deleteTitleId}
          buttonColor='danger'
          cancelButtonText={formatMessage({
            defaultMessage: 'Cancelar',
            id: 'cataloging.delete.cancel',
          })}
          confirmButtonText={formatMessage({
            defaultMessage: 'Excluir permanentemente',
            id: 'cataloging.delete.confirm.forever',
          })}
          defaultFocusedButton='cancel'
          isLoading={deleteHolding.isPending}
          title={formatMessage({
            defaultMessage: 'Excluir exemplar',
            id: 'cataloging.holdings.delete.title',
          })}
          titleProps={{ id: deleteTitleId }}
          onCancel={() => setHoldingToDelete(null)}
          onConfirm={() => confirmDelete(holdingToDelete)}
        >
          <p>
            <FormattedMessage
              defaultMessage='O exemplar {accessionNumber} será excluído permanentemente. Exemplares não vão para a lixeira, e esta ação não pode ser desfeita.'
              id='cataloging.holdings.delete.body'
              values={{ accessionNumber: holdingToDelete.accession_number }}
            />
          </p>
        </EuiConfirmModal>
      )}
    </Fragment>
  )
}

const HoldingStat: FC<{ description: string; value: number | undefined }> = ({
  description,
  value,
}) => (
  <EuiFlexItem grow={false}>
    <EuiStat
      reverse
      description={description}
      title={value ?? 0}
      titleSize='xs'
    />
  </EuiFlexItem>
)

export default HoldingsPanel
