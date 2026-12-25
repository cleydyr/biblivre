import '@vitejs/plugin-react-swc/preamble'

import flagsmith from '@flagsmith/flagsmith'
import { FlagsmithProvider } from '@flagsmith/flagsmith/react'
import {
  MutationCache,
  QueryCache,
  QueryClient,
  QueryClientProvider,
} from '@tanstack/react-query'
import { ReactQueryDevtools } from '@tanstack/react-query-devtools'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'

import messages from '../lang-compiled.json'

import { getContextPath } from './config/context-path.ts'
import {
  getFlagsmithApiUrl,
  getFlagsmithEnvironmentId,
} from './config/flagsmith-env.ts'
import LanguageProvider from './i18n/LanguageProvider.tsx'
import { initSpaMonitoring, reportQueryError } from './monitoring/spa.ts'
import { installStaleChunkReload } from './monitoring/stale-chunk-reload.ts'
import AppWithTheme from './AppWithTheme.tsx'

initSpaMonitoring()
installStaleChunkReload({
  target: window,
  storage: sessionStorage,
  reload: () => window.location.reload(),
})

// Create a client
const queryClient = new QueryClient({
  queryCache: new QueryCache({
    onError: (error) => reportQueryError(error, 'query'),
  }),
  mutationCache: new MutationCache({
    onError: (error) => reportQueryError(error, 'mutation'),
  }),
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter basename={getContextPath() || undefined}>
      <FlagsmithProvider
        flagsmith={flagsmith}
        options={{
          environmentID: getFlagsmithEnvironmentId(),
          api: getFlagsmithApiUrl(),
        }}
      >
        <QueryClientProvider client={queryClient}>
          <LanguageProvider defaultMessages={messages}>
            <AppWithTheme />
          </LanguageProvider>
          <ReactQueryDevtools initialIsOpen={false} />
        </QueryClientProvider>
      </FlagsmithProvider>
    </BrowserRouter>
  </StrictMode>,
)
