/**
 * Error monitoring for the legacy JSP/jQuery pages. Built as a classic script
 * (`static/scripts/biblivre.monitoring.js`, see vite.monitoring.config.ts) and
 * loaded by `head/start.jsp` before jQuery, so errors thrown while the other
 * scripts load are captured too.
 */
import {
  addBreadcrumb,
  captureMessage,
  init as initSentry,
  setTag,
  setUser,
} from '@sentry/browser'

import { getMonitoringConfig } from './config'
import { createPageLifecycle } from './page-lifecycle'
import { applyScope, buildSentryOptions, scrubUrl } from './sentry-options'

export interface AjaxFailure {
  url?: string
  method?: string
  status: number
  statusText?: string
  error?: string
  module?: string
  action?: string
  /** Time between sending the request and its failure. */
  elapsedMs?: number
  /** `navigator.onLine` when the request failed. */
  online?: boolean
}

export interface BiblivreMonitoringApi {
  captureAjaxFailure: (failure: AjaxFailure) => void
  breadcrumb: (category: string, message: string) => void
}

declare global {
  interface Window {
    BiblivreMonitoring?: BiblivreMonitoringApi
  }
}

const page = createPageLifecycle()

function captureAjaxFailure(failure: AjaxFailure) {
  // Requests cut short by navigating away fail with status 0; they are noise.
  if (failure.status === 0 && page.isLeavingPage()) {
    return
  }

  const target =
    failure.module || failure.action
      ? `${failure.module ?? '?'}.${failure.action ?? '?'}`
      : scrubUrl(failure.url ?? '')
  const outcome =
    failure.status === 0 ? 'network error' : `HTTP ${failure.status}`

  captureMessage(`AJAX ${outcome} on ${target}`, {
    level: 'error',
    fingerprint: [
      'ajax-failure',
      failure.module ?? '',
      failure.action ?? '',
      String(failure.status),
    ],
    tags: {
      'ajax.status': String(failure.status),
      ...(failure.status === 0 && failure.online !== undefined
        ? { 'ajax.online': String(failure.online) }
        : {}),
    },
    contexts: {
      ajax: {
        url: scrubUrl(failure.url ?? ''),
        method: failure.method,
        status: failure.status,
        statusText: failure.statusText,
        error: failure.error,
        module: failure.module,
        action: failure.action,
        elapsedMs: failure.elapsedMs,
        online: failure.online,
      },
    },
  })
}

function init() {
  const config = getMonitoringConfig()
  const options = buildSentryOptions(config)

  if (!options) {
    return
  }

  initSentry(options)
  applyScope({ setTag, setUser }, config, 'legacy')

  window.addEventListener('pagehide', page.onPageHide)
  window.addEventListener('pageshow', page.onPageShow)
  window.addEventListener('beforeunload', page.onBeforeUnload)

  window.BiblivreMonitoring = {
    captureAjaxFailure,
    breadcrumb: (category, message) =>
      addBreadcrumb({ category, message, level: 'error' }),
  }
}

init()
