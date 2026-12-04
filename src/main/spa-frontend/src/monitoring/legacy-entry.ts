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
import {
  isMissingGlobalError,
  normalizeResourcePath,
  resourceFileName,
} from './resource-errors'
import {
  applyScope,
  buildSentryOptions,
  scrubEvent,
  scrubUrl,
} from './sentry-options'

import type { ErrorEvent, EventHint } from '@sentry/browser'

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

/** Scripts and stylesheets on this page that failed to load (scrubbed paths). */
const failedResources: string[] = []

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

/**
 * Reports a script or stylesheet that failed to load. Without this only the
 * ReferenceErrors of the scripts that depend on it reach monitoring.
 */
function onResourceError(event: Event) {
  const target = event.target
  let url: string | undefined

  if (target instanceof HTMLScriptElement) {
    url = target.src
  } else if (target instanceof HTMLLinkElement && target.rel === 'stylesheet') {
    url = target.href
  }

  // Not a resource load error (or an inline script): Sentry's own handler has it.
  if (!url || page.isLeavingPage()) {
    return
  }

  const path = normalizeResourcePath(scrubUrl(url))
  failedResources.push(path)

  captureMessage(`Failed to load ${path}`, {
    level: 'error',
    fingerprint: ['resource-load-failure', resourceFileName(path)],
    tags: {
      'resource.type':
        target instanceof HTMLScriptElement ? 'script' : 'stylesheet',
    },
    contexts: { resource: { url: path, online: navigator.onLine } },
  })
}

/**
 * A missing global after a script failed to load is a consequence of that
 * failure, not a bug of its own: group it under the failed files.
 */
function groupAfterResourceFailure(
  event: ErrorEvent,
  hint: EventHint,
): ErrorEvent {
  const original = hint.originalException
  const message =
    original instanceof Error ? original.message : String(original ?? '')

  if (failedResources.length > 0 && isMissingGlobalError(message)) {
    event.fingerprint = ['after-resource-load-failure', ...failedResources]
    event.tags = { ...event.tags, 'after.resource_failure': 'true' }
  }

  return event
}

function init() {
  const config = getMonitoringConfig()
  const options = buildSentryOptions(config)

  if (!options) {
    return
  }

  initSentry({
    ...options,
    beforeSend: (event, hint) =>
      groupAfterResourceFailure(scrubEvent(event), hint),
  })
  applyScope({ setTag, setUser }, config, 'legacy')

  // Load errors of <script> and <link> don't bubble; only a capture-phase
  // listener on window sees them.
  window.addEventListener('error', onResourceError, true)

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
