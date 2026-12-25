// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'

import { downloadReportFill, NotAPdfError } from './queries'

import type { ReportFill } from '../../generated-sources'

const fill = { id: 7 } as ReportFill

function respondWith(body: string, contentType: string) {
  vi.stubGlobal(
    'fetch',
    vi.fn(() =>
      Promise.resolve(
        new Response(body, {
          status: 200,
          headers: { 'Content-Type': contentType },
        }),
      ),
    ),
  )
}

describe('downloadReportFill', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('refuses a page that is not a PDF, such as the login page', async () => {
    respondWith('<html>login</html>', 'text/html;charset=UTF-8')
    const createObjectURL = vi.fn()
    vi.stubGlobal('URL', { ...URL, createObjectURL })

    await expect(downloadReportFill(fill)).rejects.toThrow(NotAPdfError)
    expect(createObjectURL).not.toHaveBeenCalled()
  })

  it('saves a PDF', async () => {
    respondWith('%PDF-1.7', 'application/pdf')
    const createObjectURL = vi.fn(() => 'blob:report')
    const revokeObjectURL = vi.fn()
    vi.stubGlobal('URL', { ...URL, createObjectURL, revokeObjectURL })
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => {})

    await downloadReportFill(fill)

    expect(click).toHaveBeenCalled()
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:report')
  })
})
