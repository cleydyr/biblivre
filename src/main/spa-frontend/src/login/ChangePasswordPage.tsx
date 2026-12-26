import {
  EuiButton,
  EuiCallOut,
  EuiFieldPassword,
  EuiForm,
  EuiFormRow,
  EuiPanel,
  EuiSpacer,
} from '@elastic/eui'
import { Fragment, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useChangePassword } from '../api-helpers/login/hooks'
import PageTemplate from '../components/PageTemplate'

import type { FormEvent } from 'react'

const ChangePasswordPage = () => {
  const { formatMessage } = useIntl()
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [repeatPassword, setRepeatPassword] = useState('')

  const { mutate, isPending, isError, error } = useChangePassword()

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault()
    mutate({ currentPassword, newPassword, repeatPassword })
  }

  return (
    <PageTemplate
      pageTitle={formatMessage({
        defaultMessage: 'Escolha uma nova senha',
        id: 'app.changePassword.pageTitle',
      })}
    >
      <EuiPanel hasBorder paddingSize='l'>
        <EuiCallOut
          color='warning'
          iconType='lock'
          title={
            <FormattedMessage
              defaultMessage='Você está usando a senha inicial. Troque-a para continuar.'
              id='app.changePassword.reason'
            />
          }
        />
        <EuiSpacer size='m' />

        {isError ? (
          <Fragment>
            <EuiCallOut
              announceOnMount
              color='danger'
              iconType='error'
              title={
                <FormattedMessage
                  defaultMessage='Não foi possível trocar a senha'
                  id='app.changePassword.errorTitle'
                />
              }
            >
              {error.message}
            </EuiCallOut>
            <EuiSpacer size='m' />
          </Fragment>
        ) : null}

        <EuiForm component='form' onSubmit={handleSubmit}>
          <EuiFormRow
            label={
              <FormattedMessage
                defaultMessage='Senha atual'
                id='app.changePassword.field.current'
              />
            }
          >
            <EuiFieldPassword
              autoComplete='current-password'
              disabled={isPending}
              name='current_password'
              type='dual'
              value={currentPassword}
              onChange={(e) => {
                setCurrentPassword(e.target.value)
              }}
            />
          </EuiFormRow>

          <EuiFormRow
            label={
              <FormattedMessage
                defaultMessage='Nova senha'
                id='app.changePassword.field.new'
              />
            }
          >
            <EuiFieldPassword
              autoComplete='new-password'
              disabled={isPending}
              name='new_password'
              type='dual'
              value={newPassword}
              onChange={(e) => {
                setNewPassword(e.target.value)
              }}
            />
          </EuiFormRow>

          <EuiFormRow
            label={
              <FormattedMessage
                defaultMessage='Repita a nova senha'
                id='app.changePassword.field.repeat'
              />
            }
          >
            <EuiFieldPassword
              autoComplete='new-password'
              disabled={isPending}
              name='repeat_password'
              type='dual'
              value={repeatPassword}
              onChange={(e) => {
                setRepeatPassword(e.target.value)
              }}
            />
          </EuiFormRow>

          <EuiSpacer size='m' />

          <EuiButton
            fill
            disabled={isPending}
            isLoading={isPending}
            type='submit'
          >
            <FormattedMessage
              defaultMessage='Trocar senha'
              id='app.changePassword.submit'
            />
          </EuiButton>
        </EuiForm>
      </EuiPanel>
    </PageTemplate>
  )
}

export default ChangePasswordPage
