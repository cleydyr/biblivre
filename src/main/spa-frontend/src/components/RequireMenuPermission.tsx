import { EuiButton, EuiEmptyPrompt } from '@elastic/eui'
import { FormattedMessage, useIntl } from 'react-intl'
import { useNavigate } from 'react-router-dom'

import { useAuthSession } from '../api-helpers/login/hooks'
import useCheckMenuPermission from '../api-helpers/menu/hooks'

import PageLoading from './PageLoading'
import PageTemplate from './PageTemplate'

import type { FC, ReactNode } from 'react'

import type { ACTIONS } from '../api-helpers/menu/constants'

type Props = {
  action: (typeof ACTIONS)[keyof typeof ACTIONS]
  children: ReactNode
}

/** Renders the page only when the server lets the user open that menu item. */
const RequireMenuPermission: FC<Props> = ({ action, children }) => {
  const {
    data: isAllowed,
    isPending,
    isFetching,
    refetch,
  } = useCheckMenuPermission(action)

  if (isAllowed) {
    return children
  }

  if (isPending && isFetching) {
    return <PageLoading />
  }

  if (isAllowed === undefined) {
    return (
      <PermissionCheckFailed
        isRetrying={isFetching}
        onRetry={() => void refetch()}
      />
    )
  }

  return <AccessDenied />
}

const AccessDenied = () => {
  const { formatMessage } = useIntl()
  const navigate = useNavigate()
  const { data: session } = useAuthSession()

  const isLoggedOut = session?.success === true && !session.logged

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Acesso não permitido',
        id: 'app.access_denied.title',
      })}
    >
      <EuiEmptyPrompt
        actions={
          isLoggedOut ? (
            <EuiButton fill onClick={() => navigate('/spa/login')}>
              <FormattedMessage
                defaultMessage='Entrar no sistema'
                id='app.header.login'
              />
            </EuiButton>
          ) : (
            <EuiButton fill onClick={() => navigate('/spa/search')}>
              <FormattedMessage
                defaultMessage='Ir para a Pesquisa Bibliográfica'
                id='app.go_to_search'
              />
            </EuiButton>
          )
        }
        body={
          <p>
            {isLoggedOut ? (
              <FormattedMessage
                defaultMessage='Entre no sistema com um usuário que tenha permissão para abrir esta página.'
                id='app.access_denied.logged_out'
              />
            ) : (
              <FormattedMessage
                defaultMessage='Seu usuário não tem permissão para abrir esta página. Se precisar dela, fale com o administrador da biblioteca.'
                id='app.access_denied.logged_in'
              />
            )}
          </p>
        }
        color='subdued'
        iconType='lock'
      />
    </PageTemplate>
  )
}

const PermissionCheckFailed: FC<{
  isRetrying: boolean
  onRetry: () => void
}> = ({ isRetrying, onRetry }) => {
  const { formatMessage } = useIntl()

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Não foi possível abrir a página',
        id: 'app.permission_check_failed.title',
      })}
    >
      <EuiEmptyPrompt
        actions={
          <EuiButton fill isLoading={isRetrying} onClick={onRetry}>
            <FormattedMessage
              defaultMessage='Tentar novamente'
              id='app.permission_check_failed.retry'
            />
          </EuiButton>
        }
        body={
          <p>
            <FormattedMessage
              defaultMessage='Ocorreu um erro ao verificar se você tem acesso a esta página.'
              id='app.permission_check_failed.body'
            />
          </p>
        }
        color='danger'
        iconType='error'
      />
    </PageTemplate>
  )
}

export default RequireMenuPermission
