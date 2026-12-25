import { EuiPageTemplate, useEuiTheme } from '@elastic/eui'
import { useIntl } from 'react-intl'
import { Navigate, Route, Routes } from 'react-router-dom'

import ReportApp from './administration/reports/ReportApp'
import { useAuthSession } from './api-helpers/login/hooks'
import { ACTIONS } from './api-helpers/menu/constants'
import CatalogingBibliographicPage from './cataloging/CatalogingBibliographicPage'
import CirculationLendingPage from './circulation/lending'
import CirculationReservationPage from './circulation/reservation'
import UserReservationPage from './circulation/reservation/UserReservationPage'
import CirculationReturnPage from './circulation/return'
import FeatureFlag from './components/FeatureFlag'
import PageLoading from './components/PageLoading'
import PageNotFound from './components/PageNotFound'
import RequireMenuPermission from './components/RequireMenuPermission'
import {
  CATALOGING_BIBLIOGRAPHIC_FEATURE,
  CIRCULATION_LENDING_PROTOTYPE_FEATURE,
  SEARCH_INTELLIGENT_FEATURE,
  useAreFeatureFlagsLoading,
} from './config/features'
import useDocumentTitle from './hooks/useDocumentTitle'
import ChangePasswordPage from './login/ChangePasswordPage'
import LoginPage from './login/LoginPage'
import BibliographicRecordPage from './open_record/BibliographicRecordPage'
import BibliographicSearchPage from './search/BibliographicSearchPage'
import IntelligentBibliographicSearchPage from './search/intelligent/IntelligentBibliographicSearchPage'
import AppHeader from './AppHeader'
import AppSideNavigation from './AppSideNavigation'
import CirculationPage from './circulation'

import type { FC, ReactNode } from 'react'
import type { RouteObject } from 'react-router-dom'

interface AppProps {
  isDarkMode: boolean
  setIsDarkMode: (isDarkMode: boolean) => void
}

const App = ({ isDarkMode, setIsDarkMode }: AppProps) => {
  const { euiTheme } = useEuiTheme()

  const { data: session } = useAuthSession()
  const mustChangePassword =
    session?.logged === true && session.password_change_required

  return (
    // Each page renders its own `<main>`, so this wrapper must not be one.
    <EuiPageTemplate
      component='div'
      paddingSize='xl'
      restrictWidth={euiTheme.breakpoint.xl}
    >
      <EuiPageTemplate.Sidebar minWidth='max-content'>
        <AppSideNavigation />
      </EuiPageTemplate.Sidebar>
      <AppHeader isDarkMode={isDarkMode} setIsDarkMode={setIsDarkMode} />
      {mustChangePassword ? (
        <ChangePasswordPage />
      ) : (
        <Routes>
          <Route path='/spa'>
            <Route index element={<Navigate replace to='/spa/search' />} />
            {appRoutes.map((route) => (
              <Route
                key={route.path}
                element={route.element}
                path={route.path}
              />
            ))}
          </Route>
          <Route element={<PageNotFound />} path='*' />
        </Routes>
      )}
    </EuiPageTemplate>
  )
}

type FeaturePageProps = {
  name: string
  children: ReactNode
}

/** A page behind a feature flag looks like any unknown page while it is off. */
const FeaturePage: FC<FeaturePageProps> = ({ name, children }) => {
  const areFlagsLoading = useAreFeatureFlagsLoading()

  return (
    <FeatureFlag
      fallback={areFlagsLoading ? <PageLoading /> : <PageNotFound />}
      name={name}
    >
      {children}
    </FeatureFlag>
  )
}

/** The reports page does not use PageTemplate, so its title is set here. */
const ReportsPage = () => {
  const { formatMessage } = useIntl()

  useDocumentTitle(
    formatMessage({
      defaultMessage: 'Relatórios personalizados',
      id: 'app.sideNav.administration.custom_reports',
    }),
  )

  return <ReportApp />
}

const appRoutes: RouteObject[] = [
  {
    path: 'login',
    element: <LoginPage />,
  },
  {
    path: 'search/intelligent',
    element: (
      <FeaturePage name={SEARCH_INTELLIGENT_FEATURE}>
        <IntelligentBibliographicSearchPage />
      </FeaturePage>
    ),
  },
  {
    path: 'search',
    element: <BibliographicSearchPage />,
  },
  {
    path: 'record/:recordId',
    element: <BibliographicRecordPage />,
  },
  {
    path: 'cataloging/bibliographic',
    element: (
      <FeaturePage name={CATALOGING_BIBLIOGRAPHIC_FEATURE}>
        <RequireMenuPermission action={ACTIONS.CATALOGING_BIBLIOGRAPHIC}>
          <CatalogingBibliographicPage />
        </RequireMenuPermission>
      </FeaturePage>
    ),
  },
  {
    path: 'circulation_user',
    element: (
      <RequireMenuPermission action={ACTIONS.CIRCULATION_USER}>
        <CirculationPage />
      </RequireMenuPermission>
    ),
  },
  {
    path: 'circulation_lending',
    element: (
      <FeaturePage name={CIRCULATION_LENDING_PROTOTYPE_FEATURE}>
        <RequireMenuPermission action={ACTIONS.CIRCULATION_LENDING}>
          <CirculationLendingPage />
        </RequireMenuPermission>
      </FeaturePage>
    ),
  },
  {
    path: 'circulation_return',
    element: (
      <RequireMenuPermission action={ACTIONS.CIRCULATION_LENDING}>
        <CirculationReturnPage />
      </RequireMenuPermission>
    ),
  },
  {
    path: 'circulation_reservation',
    element: (
      <RequireMenuPermission action={ACTIONS.CIRCULATION_RESERVATION}>
        <CirculationReservationPage />
      </RequireMenuPermission>
    ),
  },
  {
    path: 'circulation_user_reservation',
    element: (
      <RequireMenuPermission action={ACTIONS.CIRCULATION_USER_RESERVATION}>
        <UserReservationPage />
      </RequireMenuPermission>
    ),
  },
  {
    path: 'reports',
    element: (
      <RequireMenuPermission action={ACTIONS.ADMINISTRATION_CUSTOM_REPORTS}>
        <ReportsPage />
      </RequireMenuPermission>
    ),
  },
]

export default App
