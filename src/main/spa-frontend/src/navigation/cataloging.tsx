import { FormattedMessage } from 'react-intl'
import { useLocation, useNavigate } from 'react-router-dom'

import { ACTIONS } from '../api-helpers/menu/constants'
import useCheckMenuPermission from '../api-helpers/menu/hooks'
import {
  CATALOGING_BIBLIOGRAPHIC_FEATURE,
  useFeatureFlag,
} from '../config/features'

import type { EuiSideNavItemType } from '@elastic/eui'

const BIBLIOGRAPHIC_PATH = '/spa/cataloging/bibliographic'

const useCatalogingNavigation = (): EuiSideNavItemType<unknown> => {
  const navigate = useNavigate()
  const location = useLocation()
  const isBibliographicEnabled = useFeatureFlag(
    CATALOGING_BIBLIOGRAPHIC_FEATURE,
  )

  const { data: isBibliographicMenuEnabled } = useCheckMenuPermission(
    ACTIONS.CATALOGING_BIBLIOGRAPHIC,
  )

  return {
    id: 'cataloging',
    name: (
      <FormattedMessage
        defaultMessage='Catalogação'
        id='app.sideNav.cataloging'
      />
    ),
    items: isBibliographicEnabled
      ? [
          {
            id: 'cataloging-bibliographic',
            name: (
              <FormattedMessage
                defaultMessage='Bibliográfica'
                id='app.sideNav.cataloging.bibliographic'
              />
            ),
            onClick: () => {
              navigate(BIBLIOGRAPHIC_PATH)
            },
            isSelected: location.pathname === BIBLIOGRAPHIC_PATH,
            disabled: !isBibliographicMenuEnabled,
          },
        ]
      : [],
  }
}

export default useCatalogingNavigation
