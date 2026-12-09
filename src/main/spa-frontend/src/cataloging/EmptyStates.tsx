import { EuiButton, EuiButtonEmpty, EuiEmptyPrompt } from '@elastic/eui'
import { FormattedMessage } from 'react-intl'

import { DATABASE_LABELS } from './databases'

import type { FC } from 'react'

import type { RecordDatabase } from '../api-helpers/cataloging/types'

type StartProps = {
  database: RecordDatabase
  onListAll: () => void
  onNewRecord: () => void
}

/**
 * Shown before the first search, so the page starts with the two things a
 * cataloguer comes to do instead of an empty area.
 */
export const StartPrompt: FC<StartProps> = ({
  database,
  onListAll,
  onNewRecord,
}) => (
  <EuiEmptyPrompt
    actions={[
      <EuiButton key='list' iconType='listBullet' onClick={onListAll}>
        <FormattedMessage
          defaultMessage='Listar todos'
          id='cataloging.start.list_all'
        />
      </EuiButton>,
      database !== 'trash' && (
        <EuiButtonEmpty key='new' iconType='plusCircle' onClick={onNewRecord}>
          <FormattedMessage
            defaultMessage='Catalogar um novo registro'
            id='cataloging.start.new'
          />
        </EuiButtonEmpty>
      ),
    ]}
    body={
      <p>
        <FormattedMessage
          defaultMessage='Pesquise por título, autor ou assunto para encontrar um registro da base {database} e editá-lo. Se a obra ainda não está no acervo, catalogue um novo registro.'
          id='cataloging.start.body'
          values={{ database: <b>{DATABASE_LABELS[database]}</b> }}
        />
      </p>
    }
    color='subdued'
    iconType='document'
    title={
      <h2>
        <FormattedMessage
          defaultMessage='Encontre ou catalogue um registro'
          id='cataloging.start.title'
        />
      </h2>
    }
    titleSize='xs'
  />
)

type NoRecordsProps = {
  database: RecordDatabase
  /** True when the whole database was listed rather than searched. */
  isListing: boolean
  onNewRecord: () => void
}

/** Shown when a search or listing finds no records in the database. */
export const NoRecordsPrompt: FC<NoRecordsProps> = ({
  database,
  isListing,
  onNewRecord,
}) => {
  if (database === 'trash' && isListing) {
    return (
      <EuiEmptyPrompt
        body={
          <p>
            <FormattedMessage
              defaultMessage='Registros excluídos das outras bases de dados aparecem aqui até serem excluídos permanentemente.'
              id='cataloging.empty.trash.body'
            />
          </p>
        }
        color='subdued'
        iconType='trash'
        title={
          <h2>
            <FormattedMessage
              defaultMessage='A lixeira está vazia'
              id='cataloging.empty.trash.title'
            />
          </h2>
        }
        titleSize='xs'
      />
    )
  }

  return (
    <EuiEmptyPrompt
      actions={
        database !== 'trash' && (
          <EuiButton iconType='plusCircle' onClick={onNewRecord}>
            <FormattedMessage
              defaultMessage='Catalogar um novo registro'
              id='cataloging.empty.new'
            />
          </EuiButton>
        )
      }
      body={
        <p>
          {isListing ? (
            <FormattedMessage
              defaultMessage='A base {database} ainda não tem registros. Catalogue o primeiro ou escolha outra base de dados.'
              id='cataloging.empty.listing.body'
              values={{ database: <b>{DATABASE_LABELS[database]}</b> }}
            />
          ) : (
            <FormattedMessage
              defaultMessage='Confira os termos, o tipo de material e a base de dados escolhida. A obra pode estar em outra base, ou ainda não ter sido catalogada.'
              id='cataloging.empty.search.body'
            />
          )}
        </p>
      }
      color='subdued'
      iconType='magnify'
      title={
        <h2>
          <FormattedMessage
            defaultMessage='Nenhum registro encontrado na base {database}'
            id='cataloging.empty.title'
            values={{ database: DATABASE_LABELS[database] }}
          />
        </h2>
      }
      titleSize='xs'
    />
  )
}
