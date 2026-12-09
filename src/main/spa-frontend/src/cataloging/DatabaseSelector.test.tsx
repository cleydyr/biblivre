import { EuiProvider } from '@elastic/eui'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import * as catalogingApi from '../api-helpers/cataloging'

import DatabaseSelector from './DatabaseSelector'

vi.mock('../api-helpers/cataloging', () => ({
  countBibliographicRecords: vi.fn(),
}))

const cataloging = vi.mocked(catalogingApi)
const desktopWidth = window.innerWidth

function renderSelector(onChange = vi.fn()) {
  render(
    <EuiProvider>
      <IntlProvider defaultLocale='pt-BR' locale='pt-BR'>
        <QueryClientProvider client={new QueryClient()}>
          <DatabaseSelector value='main' onChange={onChange} />
        </QueryClientProvider>
      </IntlProvider>
    </EuiProvider>,
  )

  return onChange
}

describe('DatabaseSelector', () => {
  beforeEach(() => {
    cataloging.countBibliographicRecords.mockImplementation(
      async (database) => ({
        success: true,
        count: database === 'work' ? 3 : 10,
      }),
    )
  })

  afterEach(() => {
    window.innerWidth = desktopWidth
  })

  it('uses a select with counts on phones, where buttons would truncate', async () => {
    window.innerWidth = 375
    const onChange = renderSelector()

    const select = screen.getByRole('combobox', { name: 'Base de dados' })
    expect(
      await screen.findByRole('option', { name: 'Trabalho (3)' }),
    ).toBeInTheDocument()

    await userEvent.selectOptions(select, 'work')

    expect(onChange).toHaveBeenCalledWith('work')
  })
})
