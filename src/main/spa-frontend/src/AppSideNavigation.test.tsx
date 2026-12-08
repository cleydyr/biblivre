import { EuiProvider } from '@elastic/eui'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { IntlProvider } from 'react-intl'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import AppSideNavigation from './AppSideNavigation'

vi.mock('./config/features', async () => {
  const actual =
    await vi.importActual<typeof import('./config/features')>(
      './config/features',
    )

  return {
    ...actual,
    useFeatureFlag: () => false,
  }
})

vi.mock('./api-helpers/menu/hooks', () => ({
  default: () => ({ data: true, isPending: false }),
}))

function LocationProbe() {
  const location = useLocation()

  return <div data-testid='location'>{location.pathname}</div>
}

function setViewportWidth(width: number) {
  Object.defineProperty(window, 'innerWidth', {
    configurable: true,
    value: width,
  })
}

function renderNavigation(initialPath = '/') {
  return render(
    <EuiProvider>
      <IntlProvider locale='pt-BR' messages={{}}>
        <MemoryRouter initialEntries={[initialPath]}>
          <AppSideNavigation />
          <LocationProbe />
        </MemoryRouter>
      </IntlProvider>
    </EuiProvider>,
  )
}

describe('AppSideNavigation', () => {
  beforeEach(() => {
    setViewportWidth(1280)
  })

  it('shows the section links on a wide screen', () => {
    renderNavigation()

    expect(screen.getByRole('button', { name: 'Pesquisa' })).toBeVisible()
  })

  it('keeps the menu collapsed on a phone until the toggle is used', async () => {
    setViewportWidth(375)
    const user = userEvent.setup()
    renderNavigation()

    expect(
      screen.queryByRole('button', { name: 'Pesquisa' }),
    ).not.toBeInTheDocument()

    const toggle = screen.getByRole('button', { name: /Biblivre/ })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')

    await user.click(toggle)

    expect(toggle).toHaveAttribute('aria-expanded', 'true')
    await user.click(screen.getByRole('button', { name: 'Pesquisa' }))
    await user.click(
      screen.getByRole('button', { name: 'Pesquisa Bibliográfica' }),
    )

    expect(screen.getByTestId('location')).toHaveTextContent('/spa/search')
    expect(
      screen.queryByRole('button', { name: 'Pesquisa Bibliográfica' }),
    ).not.toBeInTheDocument()
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
  })

  it('closes the phone menu when the current page is chosen again', async () => {
    setViewportWidth(375)
    const user = userEvent.setup()
    renderNavigation('/spa/search')

    const toggle = screen.getByRole('button', { name: /Biblivre/ })
    await user.click(toggle)
    await user.click(
      screen.getByRole('button', { name: 'Pesquisa Bibliográfica' }),
    )

    expect(screen.getByTestId('location')).toHaveTextContent('/spa/search')
    expect(
      screen.queryByRole('button', { name: 'Pesquisa Bibliográfica' }),
    ).not.toBeInTheDocument()
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
  })
})
