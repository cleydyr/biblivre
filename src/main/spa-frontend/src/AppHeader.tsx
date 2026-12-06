import {
  EuiButton,
  EuiButtonEmpty,
  EuiButtonIcon,
  EuiFlexGroup,
  EuiHeader,
  EuiHeaderSection,
  EuiHeaderSectionItem,
  EuiHeaderSectionItemButton,
  EuiHorizontalRule,
  EuiIcon,
  EuiLink,
  EuiPopover,
  EuiText,
  EuiToolTip,
  useGeneratedHtmlId,
  useIsWithinMaxBreakpoint,
} from '@elastic/eui'
import { Fragment, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { useNavigate } from 'react-router-dom'

import { BIBLIVRE_ENDPOINT } from './api-helpers/constants'
import { useAuthSession, useLegacyLogout } from './api-helpers/login/hooks'
import { useSchemasList } from './api-helpers/schema/hooks'
import { useSchemaQueryParams } from './api-helpers/schema/useSchemaQueryParams'
import LibraryHeading from './components/LibraryHeading'
import { getLegacyLibraryUrl } from './getLegacyLibraryUrl'
import messages from './messages'
import SchemaSelectionModal from './SchemaSelectionModal'

import type { FC } from 'react'

import type {
  LoggedLoginSessionResponse,
  LoginSessionResponse,
} from './api-helpers/types'

type Props = {
  isDarkMode: boolean
  setIsDarkMode: (isDarkMode: boolean) => void
}

function isLoggedInSession(
  session: LoginSessionResponse | undefined,
): session is LoggedLoginSessionResponse {
  return (
    session?.success === true && 'logged' in session && session.logged === true
  )
}

const AppHeader: FC<Props> = ({ isDarkMode, setIsDarkMode }) => {
  const { formatMessage } = useIntl()
  const navigate = useNavigate()

  const { data: session, isPending: isSessionPending } = useAuthSession()
  const { mutate: logout, isPending: isLogoutPending } = useLegacyLogout()
  const { data: schemasList, isPending: isSchemasPending } = useSchemasList()
  const schemas = schemasList?.schemas
  const isBoundSchema = schemasList?.bound ?? false

  const [isSchemaModalOpen, setIsSchemaModalOpen] = useState(false)

  const { activeSchemaId, applyActiveSchema } = useSchemaQueryParams({
    schemas,
    setIsSchemaModalOpen,
  })

  const loggedIn = isLoggedInSession(session)
  const darkModeButtonLabel = formatMessage(messages.darkButtonDescription)

  const activeSchema = schemas?.find((s) => s.schema === activeSchemaId)

  // Below EUI's 'l' breakpoint (phones and portrait tablets) the right-hand
  // items no longer fit next to the back link, so they collapse into a menu.
  const isCompact = useIsWithinMaxBreakpoint('m')
  const [isMenuOpen, setIsMenuOpen] = useState(false)
  const menuPopoverId = useGeneratedHtmlId({ prefix: 'appHeaderMenu' })
  const closeMenu = () => setIsMenuOpen(false)

  const handleAuthClick = () => {
    closeMenu()
    if (loggedIn) {
      logout()
    } else {
      navigate('/spa/login')
    }
  }

  const openSchemaModal = () => {
    closeMenu()
    setIsSchemaModalOpen(true)
  }

  const toggleDarkMode = () => setIsDarkMode(!isDarkMode)

  const hasSchemas = Boolean(schemas && schemas.length > 0)
  const canChooseSchema = Boolean(schemas && schemas.length > 1)

  const libraryHeading =
    hasSchemas && (activeSchema || activeSchemaId) ? (
      <LibraryHeading
        name={activeSchema?.name ?? activeSchemaId}
        subtitle={activeSchema?.subtitle}
        subtitleMaxWidth={isCompact ? '100%' : '200px'}
        titleSize='s'
      />
    ) : null

  const chooseSchemaLabel = (
    <FormattedMessage
      defaultMessage='Escolher biblioteca'
      id='app.header.schema.choose_library'
    />
  )

  const authLabel = loggedIn ? (
    <FormattedMessage defaultMessage='Sair' id='app.header.logout' />
  ) : (
    <FormattedMessage
      defaultMessage='Entrar no sistema'
      id='app.header.login'
    />
  )

  const username = loggedIn ? (
    <EuiText css={{ fontWeight: 500 }} size='s'>
      {session.username}
    </EuiText>
  ) : null

  return (
    <Fragment>
      <EuiHeader>
        <EuiHeaderSection css={{ minWidth: 0 }} side='left'>
          <EuiHeaderSectionItem css={{ minWidth: 0 }}>
            <EuiLink
              css={{ minWidth: 0 }}
              href={getLegacyLibraryUrl(
                schemas,
                activeSchemaId,
                BIBLIVRE_ENDPOINT,
                isBoundSchema,
              )}
            >
              <EuiFlexGroup
                alignItems='center'
                gutterSize='s'
                responsive={false}
                wrap={false}
              >
                <EuiIcon aria-hidden type='chevronSingleLeft' />
                <span
                  css={{
                    minWidth: 0,
                    overflow: 'hidden',
                    textOverflow: 'ellipsis',
                    whiteSpace: 'nowrap',
                  }}
                >
                  <FormattedMessage
                    defaultMessage='Voltar para a interface clássica'
                    id='app.header.back_to_legacy'
                  />
                </span>
              </EuiFlexGroup>
            </EuiLink>
          </EuiHeaderSectionItem>
        </EuiHeaderSection>
        {isCompact ? (
          <EuiHeaderSection side='right'>
            <EuiHeaderSectionItem>
              <EuiPopover
                repositionOnScroll
                anchorPosition='downRight'
                aria-label={formatMessage(messages.headerMenuButton)}
                button={
                  <EuiHeaderSectionItemButton
                    aria-controls={menuPopoverId}
                    aria-expanded={isMenuOpen}
                    aria-haspopup='true'
                    aria-label={formatMessage(messages.headerMenuButton)}
                    isLoading={isSessionPending || isLogoutPending}
                    onClick={() => setIsMenuOpen((open) => !open)}
                  >
                    <EuiIcon aria-hidden type='menu' />
                  </EuiHeaderSectionItemButton>
                }
                closePopover={closeMenu}
                id={menuPopoverId}
                isOpen={isMenuOpen}
                panelPaddingSize='m'
                panelProps={{
                  css: { width: 'min(320px, calc(100vw - 16px))' },
                }}
              >
                <EuiFlexGroup direction='column' gutterSize='s'>
                  {libraryHeading}
                  {canChooseSchema ? (
                    <EuiButtonEmpty
                      css={{ alignSelf: 'flex-start' }}
                      flush='left'
                      iconType='database'
                      isLoading={isSchemasPending}
                      size='s'
                      onClick={openSchemaModal}
                    >
                      {chooseSchemaLabel}
                    </EuiButtonEmpty>
                  ) : null}
                  {libraryHeading || canChooseSchema ? (
                    <EuiHorizontalRule margin='xs' />
                  ) : null}
                  {username}
                  <EuiButton
                    fullWidth
                    isLoading={isSessionPending || isLogoutPending}
                    size='s'
                    onClick={handleAuthClick}
                  >
                    {authLabel}
                  </EuiButton>
                  <EuiButtonEmpty
                    css={{ alignSelf: 'flex-start' }}
                    flush='left'
                    iconType={isDarkMode ? 'sun' : 'moon'}
                    size='s'
                    onClick={toggleDarkMode}
                  >
                    {darkModeButtonLabel}
                  </EuiButtonEmpty>
                </EuiFlexGroup>
              </EuiPopover>
            </EuiHeaderSectionItem>
          </EuiHeaderSection>
        ) : (
          <EuiHeaderSection side='right'>
            <EuiHeaderSectionItem>
              <EuiFlexGroup
                alignItems='center'
                gutterSize='s'
                responsive={false}
              >
                {hasSchemas ? (
                  <EuiFlexGroup
                    alignItems='center'
                    gutterSize='xs'
                    responsive={false}
                  >
                    {libraryHeading}
                    {canChooseSchema ? (
                      <EuiButtonEmpty
                        isLoading={isSchemasPending}
                        size='s'
                        onClick={openSchemaModal}
                      >
                        {chooseSchemaLabel}
                      </EuiButtonEmpty>
                    ) : null}
                  </EuiFlexGroup>
                ) : null}
                {username}
                <EuiButton
                  isLoading={isSessionPending || isLogoutPending}
                  size='s'
                  onClick={handleAuthClick}
                >
                  {authLabel}
                </EuiButton>
              </EuiFlexGroup>
            </EuiHeaderSectionItem>
            <EuiHeaderSectionItem>
              <EuiToolTip
                disableScreenReaderOutput
                content={darkModeButtonLabel}
              >
                <EuiButtonIcon
                  aria-label={darkModeButtonLabel}
                  iconType={isDarkMode ? 'sun' : 'moon'}
                  onClick={toggleDarkMode}
                />
              </EuiToolTip>
            </EuiHeaderSectionItem>
          </EuiHeaderSection>
        )}
      </EuiHeader>
      {schemas && schemas.length > 1 ? (
        <SchemaSelectionModal
          initialSchemaId={activeSchemaId}
          isOpen={isSchemaModalOpen}
          schemas={schemas}
          onClose={() => setIsSchemaModalOpen(false)}
          onConfirm={(schemaId) => {
            applyActiveSchema(schemaId)
            setIsSchemaModalOpen(false)
            navigate('/spa/search', { replace: true })
          }}
        />
      ) : null}
    </Fragment>
  )
}

export default AppHeader
