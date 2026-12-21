import { FormattedMessage } from 'react-intl'
import { useLocation, useNavigate } from 'react-router-dom'

import { ACTIONS } from '../api-helpers/menu/constants'
import useCheckMenuPermission from '../api-helpers/menu/hooks'
import {
  CIRCULATION_LENDING_PROTOTYPE_FEATURE,
  useFeatureFlag,
} from '../config/features'

import type { EuiSideNavItemType } from '@elastic/eui'

const useCirculationNavigation = (): EuiSideNavItemType<unknown> => {
  const navigate = useNavigate()
  const location = useLocation()
  const isLendingPrototypeEnabled = useFeatureFlag(
    CIRCULATION_LENDING_PROTOTYPE_FEATURE,
  )

  const { data: isUserMenuEnabled } = useCheckMenuPermission(
    ACTIONS.CIRCULATION_USER,
  )
  const { data: isLendingMenuEnabled } = useCheckMenuPermission(
    ACTIONS.CIRCULATION_LENDING,
  )
  const { data: isReservationMenuEnabled } = useCheckMenuPermission(
    ACTIONS.CIRCULATION_RESERVATION,
  )
  const { data: isUserReservationMenuEnabled } = useCheckMenuPermission(
    ACTIONS.CIRCULATION_USER_RESERVATION,
  )

  return {
    id: 'circulation',
    name: (
      <FormattedMessage
        defaultMessage='Circulação'
        id='app.sideNav.circulation'
      />
    ),
    items: [
      {
        id: 'user',
        name: (
          <FormattedMessage
            defaultMessage='Cadastro de usuários'
            id='app.sideNav.circulation.user'
          />
        ),
        onClick: () => {
          navigate('/spa/circulation_user')
        },
        isSelected: location.pathname === '/spa/circulation_user',
        disabled: !isUserMenuEnabled,
      },
      ...(isLendingPrototypeEnabled
        ? [
            {
              id: 'lending',
              name: (
                <FormattedMessage
                  defaultMessage='Empréstimo'
                  id='app.sideNav.circulation.lending'
                />
              ),
              onClick: () => {
                navigate('/spa/circulation_lending')
              },
              isSelected: location.pathname === '/spa/circulation_lending',
              disabled: !isLendingMenuEnabled,
            },
          ]
        : []),
      {
        id: 'return',
        name: (
          <FormattedMessage
            defaultMessage='Devolução'
            id='app.sideNav.circulation.return'
          />
        ),
        onClick: () => {
          navigate('/spa/circulation_return')
        },
        isSelected: location.pathname === '/spa/circulation_return',
        disabled: !isLendingMenuEnabled,
      },
      {
        id: 'reservation',
        name: (
          <FormattedMessage
            defaultMessage='Reservas'
            id='app.sideNav.circulation.reservation'
          />
        ),
        onClick: () => {
          navigate('/spa/circulation_reservation')
        },
        isSelected: location.pathname === '/spa/circulation_reservation',
        disabled: !isReservationMenuEnabled,
      },
      // Only reader logins can have this permission, never staff ones.
      ...(isUserReservationMenuEnabled
        ? [
            {
              id: 'user-reservation',
              name: (
                <FormattedMessage
                  defaultMessage='Reservas do Leitor'
                  id='app.sideNav.circulation.user_reservation'
                />
              ),
              onClick: () => {
                navigate('/spa/circulation_user_reservation')
              },
              isSelected:
                location.pathname === '/spa/circulation_user_reservation',
            },
          ]
        : []),
    ],
  }
}

export default useCirculationNavigation
