import { act } from '@testing-library/react'
import { vi } from 'vitest'

// Stand-in for @zxing/browser: use with
// vi.mock('@zxing/browser', () => import('<path>/test/zxingMock'))

type ScanResult = { getText: () => string }
type Controls = { stop: () => void }
type DecodeCallback = (
  result: ScanResult | undefined,
  error: unknown,
  controls: Controls,
) => void

export const scannerState = {
  callback: null as DecodeCallback | null,
  controls: { stop: vi.fn() },
  cameraError: null as Error | null,
  hints: null as Map<unknown, unknown> | null,
}

export class BrowserMultiFormatReader {
  constructor(hints?: Map<unknown, unknown>) {
    scannerState.hints = hints ?? null
  }

  decodeFromConstraints(
    _constraints: MediaStreamConstraints,
    _video: HTMLVideoElement,
    callback: DecodeCallback,
  ): Promise<Controls> {
    if (scannerState.cameraError) {
      return Promise.reject(scannerState.cameraError)
    }

    scannerState.callback = callback

    return Promise.resolve(scannerState.controls)
  }
}

export const resetScanner = () => {
  scannerState.callback = null
  scannerState.controls = { stop: vi.fn() }
  scannerState.cameraError = null
  scannerState.hints = null
}

export const emitScan = (text: string) => {
  const { callback, controls } = scannerState

  if (!callback) {
    throw new Error('the scanner is not decoding')
  }

  act(() => {
    callback({ getText: () => text }, undefined, controls)
  })
}
