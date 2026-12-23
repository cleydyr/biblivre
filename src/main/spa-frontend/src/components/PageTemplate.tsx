import { EuiPageTemplate, useEuiTheme } from '@elastic/eui'

import useDocumentTitle from '../hooks/useDocumentTitle'

import type { FC, ReactNode } from 'react'

type PageTemplateProps = {
  pageTitle: string
  /** Browser tab title, when it should say more than the page heading. */
  documentTitle?: string
  rightSideItems?: ReactNode[]
  children: ReactNode
}

/** Renders the `<main>` landmark: use it once per page, never nested. */
const PageTemplate: FC<PageTemplateProps> = ({
  pageTitle,
  documentTitle = pageTitle,
  rightSideItems,
  children,
}) => {
  const { euiTheme } = useEuiTheme()

  useDocumentTitle(documentTitle)

  return (
    <EuiPageTemplate
      grow={false}
      paddingSize='xl'
      restrictWidth={euiTheme.breakpoint.l}
    >
      <EuiPageTemplate.Header
        pageTitle={pageTitle}
        rightSideItems={rightSideItems}
      />

      <EuiPageTemplate.Section>{children}</EuiPageTemplate.Section>
    </EuiPageTemplate>
  )
}

export default PageTemplate
