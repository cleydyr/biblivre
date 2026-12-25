import { useEffect } from 'react'
import { useIntl } from 'react-intl'

/** Names the browser tab after the page (WCAG 2.4.2 Page Titled). */
const useDocumentTitle = (pageTitle: string) => {
  const { formatMessage } = useIntl()

  const documentTitle = formatMessage(
    {
      defaultMessage: '{pageTitle} – Biblivre',
      id: 'app.document_title',
    },
    { pageTitle },
  )

  useEffect(() => {
    document.title = documentTitle
  }, [documentTitle])
}

export default useDocumentTitle
