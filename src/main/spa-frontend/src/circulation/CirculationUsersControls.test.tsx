import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { emitScan, resetScanner, scannerState } from '../test/zxingMock'

import CirculationUsersControls from './CirculationUsersControls'

import type { CirculationSearchControlConfig } from './types'

vi.mock('@zxing/browser', () => import('../test/zxingMock'))

vi.mock('../api-helpers/user-searchable-fields/hooks', () => ({
  useUserSearchableFields: () => ({ data: [], isLoading: false }),
}))

vi.mock('../legacy_translations/context', () => ({
  useLegacyTranslator: () => ({
    getLegacyTranslation: (key: string) => key,
    getLegacyUserFieldTranslation: (key: string) => key,
  }),
}))

describe('CirculationUsersControls', () => {
  beforeEach(() => {
    resetScanner()
  })

  it('searches users by a scanned, unpadded card id', async () => {
    const user = userEvent.setup()
    const searchConfig: CirculationSearchControlConfig = {
      query: '',
      searchField: '',
      isAdvancedSearch: false,
    }
    const onSearchConfigChange = vi.fn()
    const onSearchUsers = vi.fn()

    render(
      <IntlProvider locale='pt-BR' messages={{}}>
        <CirculationUsersControls
          isLoading={false}
          searchConfig={searchConfig}
          onSearchConfigChange={onSearchConfigChange}
          onSearchUsers={onSearchUsers}
        />
      </IntlProvider>,
    )

    await user.click(
      screen.getByRole('button', { name: 'Escanear código de barras' }),
    )
    await waitFor(() => {
      expect(scannerState.callback).not.toBeNull()
    })
    emitScan('0000000123')

    const scannedConfig = { ...searchConfig, query: '123' }
    expect(onSearchConfigChange).toHaveBeenCalledWith(scannedConfig)
    expect(onSearchUsers).toHaveBeenCalledWith(scannedConfig)
  })
})
