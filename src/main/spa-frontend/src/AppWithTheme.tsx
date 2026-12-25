import { EuiProvider } from '@elastic/eui'
import { ErrorBoundary } from '@sentry/react'
import { useState } from 'react'

import { useTranslations } from './api-helpers/translations/hooks'
import LoadingState from './components/LoadingState'
import AppErrorFallback from './monitoring/AppErrorFallback'
import { ToastProvider } from './toasts/ToastProvider'
import App from './App'

const AppWithTheme = () => {
  const [isDarkMode, setIsDarkMode] = useState(false)
  // Waiting keeps a screen reader from starting to read the page in one
  // language and finishing in another.
  const { isPending: isLanguagePending } = useTranslations()

  return (
    <EuiProvider colorMode={isDarkMode ? 'dark' : 'light'}>
      <ErrorBoundary fallback={<AppErrorFallback />}>
        <ToastProvider>
          {isLanguagePending ? (
            <LoadingState />
          ) : (
            <App isDarkMode={isDarkMode} setIsDarkMode={setIsDarkMode} />
          )}
        </ToastProvider>
      </ErrorBoundary>
    </EuiProvider>
  )
}

export default AppWithTheme
