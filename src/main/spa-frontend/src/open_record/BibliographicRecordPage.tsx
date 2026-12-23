import { useIntl } from 'react-intl'
import { useParams } from 'react-router-dom'

import PageNotFound from '../components/PageNotFound'
import PageTemplate from '../components/PageTemplate'
import { useOpenBibliographicRecord } from '../search/hooks'

import BibliographicRecordDetails from './BibliographicRecordDetails'
import { isValidRecordId } from './lib'

import type { FC } from 'react'

const BibliographicRecordPage = () => {
  const { recordId } = useParams()

  if (!isValidRecordId(recordId)) {
    return <PageNotFound />
  }

  return <ValidBibliographicRecordPage recordId={Number(recordId)} />
}

const ValidBibliographicRecordPage: FC<{ recordId: number }> = ({
  recordId,
}) => {
  const { formatMessage } = useIntl()
  const { data: record } = useOpenBibliographicRecord(recordId)

  const pageTitle = formatMessage({
    defaultMessage: 'Registro Bibliográfico',
    id: 'bibliographic-record.header.1',
  })

  const recordTitle = record?.success ? record.data.title : undefined

  return (
    <PageTemplate
      documentTitle={recordTitle ? `${recordTitle} – ${pageTitle}` : pageTitle}
      pageTitle={pageTitle}
    >
      <BibliographicRecordDetails recordId={recordId} />
    </PageTemplate>
  )
}

export default BibliographicRecordPage
