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
import {
  InlineLanguageSelector,
  LanguageAnnouncement,
  LanguageSelector,
} from './components/LanguageSelector'
import LibraryHeading from './components/LibraryHeading'
import { getLegacyLibraryUrl } from './getLegacyLibraryUrl'
import messages from './messages'
import SchemaSelectionModal from './SchemaSelectionModal'

import type { FC, ReactNode } from 'react'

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

type HeaderActionsProps = {
  libraryHeading: ReactNode
  canChooseSchema: boolean
  isSchemasPending: boolean
  onChooseSchema: () => void
  username: ReactNode
  authLabel: ReactNode
  isAuthPending: boolean
  onAuthClick: () => void
  isDarkMode: boolean
  darkModeLabel: string
  onToggleDarkMode: () => void
}

const chooseSchemaLabel = (
  <FormattedMessage
    defaultMessage='Escolher biblioteca'
    id='app.header.schema.choose_library'
  />
)

const BackToLegacyLink: FC<{ href: string }> = ({ href }) => (
  <EuiLink css={{ minWidth: 0 }} href={href}>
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
)

/** Phones and portrait tablets: every right-hand action behind one menu button. */
const CompactHeaderActions: FC<HeaderActionsProps> = ({
  libraryHeading,
  canChooseSchema,
  isSchemasPending,
  onChooseSchema,
  username,
  authLabel,
  isAuthPending,
  onAuthClick,
  isDarkMode,
  darkModeLabel,
  onToggleDarkMode,
}) => {
  const { formatMessage } = useIntl()
  const [isMenuOpen, setIsMenuOpen] = useState(false)
  const menuPopoverId = useGeneratedHtmlId({ prefix: 'appHeaderMenu' })
  const menuLabel = formatMessage(messages.headerMenuButton)

  const closeMenuThen = (action: () => void) => () => {
    setIsMenuOpen(false)
    action()
  }

  return (
    <EuiPopover
      repositionOnScroll
      anchorPosition='downRight'
      aria-label={menuLabel}
      button={
        <EuiHeaderSectionItemButton
          aria-controls={menuPopoverId}
          aria-expanded={isMenuOpen}
          aria-haspopup='true'
          aria-label={menuLabel}
          isLoading={isAuthPending}
          onClick={() => setIsMenuOpen((open) => !open)}
        >
          <EuiIcon aria-hidden type='menu' />
        </EuiHeaderSectionItemButton>
      }
      closePopover={() => setIsMenuOpen(false)}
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
            onClick={closeMenuThen(onChooseSchema)}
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
          isLoading={isAuthPending}
          size='s'
          onClick={closeMenuThen(onAuthClick)}
        >
          {authLabel}
        </EuiButton>
        <EuiButtonEmpty
          css={{ alignSelf: 'flex-start' }}
          flush='left'
          iconType={isDarkMode ? 'sun' : 'moon'}
          size='s'
          onClick={closeMenuThen(onToggleDarkMode)}
        >
          {darkModeLabel}
        </EuiButtonEmpty>
        <InlineLanguageSelector />
      </EuiFlexGroup>
    </EuiPopover>
  )
}

/** Wide screens: right-hand actions laid out inline. */
const InlineHeaderActions: FC<HeaderActionsProps> = ({
  libraryHeading,
  canChooseSchema,
  isSchemasPending,
  onChooseSchema,
  username,
  authLabel,
  isAuthPending,
  onAuthClick,
  isDarkMode,
  darkModeLabel,
  onToggleDarkMode,
}) => (
  <Fragment>
    <EuiHeaderSectionItem>
      <EuiFlexGroup alignItems='center' gutterSize='s' responsive={false}>
        {libraryHeading || canChooseSchema ? (
          <EuiFlexGroup alignItems='center' gutterSize='xs' responsive={false}>
            {libraryHeading}
            {canChooseSchema ? (
              <EuiButtonEmpty
                isLoading={isSchemasPending}
                size='s'
                onClick={onChooseSchema}
              >
                {chooseSchemaLabel}
              </EuiButtonEmpty>
            ) : null}
          </EuiFlexGroup>
        ) : null}
        {username}
        <EuiButton isLoading={isAuthPending} size='s' onClick={onAuthClick}>
          {authLabel}
        </EuiButton>
      </EuiFlexGroup>
    </EuiHeaderSectionItem>
    <EuiHeaderSectionItem>
      <LanguageSelector />
    </EuiHeaderSectionItem>
    <EuiHeaderSectionItem>
      <EuiToolTip disableScreenReaderOutput content={darkModeLabel}>
        <EuiButtonIcon
          aria-label={darkModeLabel}
          iconType={isDarkMode ? 'sun' : 'moon'}
          onClick={onToggleDarkMode}
        />
      </EuiToolTip>
    </EuiHeaderSectionItem>
  </Fragment>
)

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

  // Below EUI's 'l' breakpoint (phones and portrait tablets) the right-hand
  // items no longer fit next to the back link, so they collapse into a menu.
  const isCompact = useIsWithinMaxBreakpoint('m')

  const loggedIn = isLoggedInSession(session)
  const activeSchema = schemas?.find((s) => s.schema === activeSchemaId)
  const showLibraryHeading = Boolean(
    schemas?.length && (activeSchema || activeSchemaId),
  )

  const handleAuthClick = () => {
    if (loggedIn) {
      logout()
    } else {
      navigate('/spa/login')
    }
  }

  const actionsProps: HeaderActionsProps = {
    libraryHeading: showLibraryHeading ? (
      <LibraryHeading
        name={activeSchema?.name ?? activeSchemaId}
        subtitle={activeSchema?.subtitle}
        subtitleMaxWidth={isCompact ? '100%' : '200px'}
        titleSize='s'
      />
    ) : null,
    canChooseSchema: (schemas?.length ?? 0) > 1,
    isSchemasPending,
    onChooseSchema: () => setIsSchemaModalOpen(true),
    username: loggedIn ? (
      <EuiText css={{ fontWeight: 500 }} size='s'>
        {session.username}
      </EuiText>
    ) : null,
    authLabel: loggedIn ? (
      <FormattedMessage defaultMessage='Sair' id='app.header.logout' />
    ) : (
      <FormattedMessage
        defaultMessage='Entrar no sistema'
        id='app.header.login'
      />
    ),
    isAuthPending: isSessionPending || isLogoutPending,
    onAuthClick: handleAuthClick,
    isDarkMode,
    darkModeLabel: formatMessage(messages.darkButtonDescription),
    onToggleDarkMode: () => setIsDarkMode(!isDarkMode),
  }

  return (
    <Fragment>
      <LanguageAnnouncement />
      <header>
        <EuiHeader>
          <EuiHeaderSection css={{ minWidth: 0 }} side='left'>
            <EuiHeaderSectionItem css={{ minWidth: 0 }}>
              <BackToLegacyLink
                href={getLegacyLibraryUrl(
                  schemas,
                  activeSchemaId,
                  BIBLIVRE_ENDPOINT,
                  isBoundSchema,
                )}
              />
            </EuiHeaderSectionItem>
          </EuiHeaderSection>
          <EuiHeaderSection side='right'>
            {isCompact ? (
              <EuiHeaderSectionItem>
                <CompactHeaderActions {...actionsProps} />
              </EuiHeaderSectionItem>
            ) : (
              <InlineHeaderActions {...actionsProps} />
            )}
          </EuiHeaderSection>
        </EuiHeader>
      </header>
      {isSchemaModalOpen && schemas && schemas.length > 1 ? (
        <SchemaSelectionModal
          initialSchemaId={activeSchemaId}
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
