import useAdministrationNavigation from './administration'
import useCatalogingNavigation from './cataloging'
import useCirculationNavigation from './circulation'
import useSearchNavigation from './search'

const useNavigationItems = () => {
  return [
    useSearchNavigation(),
    useCatalogingNavigation(),
    useCirculationNavigation(),
    useAdministrationNavigation(),
  ]
}

export default useNavigationItems
