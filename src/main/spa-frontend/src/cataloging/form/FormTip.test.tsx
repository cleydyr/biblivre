import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it } from 'vitest'

import FormTip from './FormTip'

const renderTip = () =>
  render(
    <IntlProvider locale='pt-BR'>
      <FormTip />
    </IntlProvider>,
  )

describe('FormTip', () => {
  beforeEach(() => localStorage.clear())

  it('explains the form until it is dismissed, then stays hidden', async () => {
    const { unmount } = renderTip()

    expect(screen.getByText('Como preencher o formulário')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /dismiss/i }))

    expect(
      screen.queryByText('Como preencher o formulário'),
    ).not.toBeInTheDocument()

    unmount()
    renderTip()

    expect(
      screen.queryByText('Como preencher o formulário'),
    ).not.toBeInTheDocument()
  })
})
