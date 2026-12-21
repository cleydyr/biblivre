import { EuiPageTemplate, useEuiTheme } from '@elastic/eui'
import { Route, Routes } from 'react-router-dom'

import ReportApp from './administration/reports/ReportApp'
import { ACTIONS } from './api-helpers/menu/constants'
import useCheckMenuPermission from './api-helpers/menu/hooks'
import CatalogingBibliographicPage from './cataloging/CatalogingBibliographicPage'
import CirculationLendingPage from './circulation/lending'
import CirculationReservationPage from './circulation/reservation'
import UserReservationPage from './circulation/reservation/UserReservationPage'
import CirculationReturnPage from './circulation/return'
import FeatureFlag from './components/FeatureFlag'
import {
  CATALOGING_BIBLIOGRAPHIC_FEATURE,
  CIRCULATION_LENDING_PROTOTYPE_FEATURE,
  SEARCH_INTELLIGENT_FEATURE,
} from './config/features'
import LoginPage from './login/LoginPage'
import BibliographicRecordPage from './open_record/BibliographicRecordPage'
import BibliographicSearchPage from './search/BibliographicSearchPage'
import IntelligentBibliographicSearchPage from './search/intelligent/IntelligentBibliographicSearchPage'
import AppHeader from './AppHeader'
import AppSideNavigation from './AppSideNavigation'
import CirculationPage from './circulation'

import type { RouteObject } from 'react-router-dom'

interface AppProps {
  isDarkMode: boolean
  setIsDarkMode: (isDarkMode: boolean) => void
}

const App = ({ isDarkMode, setIsDarkMode }: AppProps) => {
  const { euiTheme } = useEuiTheme()

  const routes = useAppRoutes()

  return (
    <EuiPageTemplate paddingSize='xl' restrictWidth={euiTheme.breakpoint.xl}>
      <EuiPageTemplate.Sidebar minWidth='max-content'>
        <AppSideNavigation />
      </EuiPageTemplate.Sidebar>
      <AppHeader isDarkMode={isDarkMode} setIsDarkMode={setIsDarkMode} />
      <Routes>
        <Route path='/spa'>
          {routes.map((route) => (
            <Route key={route.path} element={route.element} path={route.path} />
          ))}
        </Route>
      </Routes>
    </EuiPageTemplate>
  )
}

const useAppRoutes = (): RouteObject[] => [
  {
    path: 'login',
    element: <LoginPage />,
  },
  {
    path: 'search/intelligent',
    element: (
      <FeatureFlag name={SEARCH_INTELLIGENT_FEATURE}>
        <IntelligentBibliographicSearchPage />
      </FeatureFlag>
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
  useCheckedMenuRoute(
    {
      path: 'cataloging/bibliographic',
      element: (
        <FeatureFlag name={CATALOGING_BIBLIOGRAPHIC_FEATURE}>
          <CatalogingBibliographicPage />
        </FeatureFlag>
      ),
    },
    ACTIONS.CATALOGING_BIBLIOGRAPHIC,
  ),
  useCheckedMenuRoute(
    {
      path: 'circulation_user',
      element: <CirculationPage />,
    },
    ACTIONS.CIRCULATION_USER,
  ),
  useCheckedMenuRoute(
    {
      path: 'circulation_lending',
      element: (
        <FeatureFlag name={CIRCULATION_LENDING_PROTOTYPE_FEATURE}>
          <CirculationLendingPage />
        </FeatureFlag>
      ),
    },
    ACTIONS.CIRCULATION_LENDING,
  ),
  useCheckedMenuRoute(
    {
      path: 'circulation_return',
      element: <CirculationReturnPage />,
    },
    ACTIONS.CIRCULATION_LENDING,
  ),
  useCheckedMenuRoute(
    {
      path: 'circulation_reservation',
      element: <CirculationReservationPage />,
    },
    ACTIONS.CIRCULATION_RESERVATION,
  ),
  useCheckedMenuRoute(
    {
      path: 'circulation_user_reservation',
      element: <UserReservationPage />,
    },
    ACTIONS.CIRCULATION_USER_RESERVATION,
  ),
  useCheckedMenuRoute(
    {
      path: 'reports',
      element: <ReportApp />,
    },
    ACTIONS.ADMINISTRATION_CUSTOM_REPORTS,
  ),
]

function useCheckedMenuRoute(
  route: RouteObject,
  action: (typeof ACTIONS)[keyof typeof ACTIONS],
): RouteObject {
  const { data: isMenuEnabled } = useCheckMenuPermission(action)

  if (!isMenuEnabled) {
    return {
      ...route,
      element: null, // TODO: add a component to show that the route is disabled or not found
    }
  }

  return route
}

export default App
