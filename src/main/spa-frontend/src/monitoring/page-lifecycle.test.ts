import { describe, expect, it } from 'vitest'

import { createPageLifecycle, UNLOAD_GRACE_MS } from './page-lifecycle'

describe('createPageLifecycle', () => {
  it('treats a hidden page as leaving until it is shown again', () => {
    const page = createPageLifecycle(() => 0)

    expect(page.isLeavingPage()).toBe(false)

    page.onPageHide()
    expect(page.isLeavingPage()).toBe(true)

    page.onPageShow()
    expect(page.isLeavingPage()).toBe(false)
  })

  it('only counts beforeunload for a short while', () => {
    let now = 1000
    const page = createPageLifecycle(() => now)

    page.onBeforeUnload()
    expect(page.isLeavingPage()).toBe(true)

    // A cancelled prompt or a download never unloads the page.
    now += UNLOAD_GRACE_MS
    expect(page.isLeavingPage()).toBe(false)
  })
})
