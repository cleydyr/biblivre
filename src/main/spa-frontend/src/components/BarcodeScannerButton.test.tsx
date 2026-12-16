import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { BarcodeFormat, DecodeHintType } from '@zxing/library'
import { IntlProvider } from 'react-intl'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { emitScan, resetScanner, scannerState } from '../test/zxingMock'

import BarcodeScannerButton from './BarcodeScannerButton'
import { normalizeScannedText } from './normalizeScannedText'

vi.mock('@zxing/browser', () => import('../test/zxingMock'))

const renderButton = (formats?: BarcodeFormat[]) => {
  const onScan = vi.fn()

  render(
    <IntlProvider locale='pt-BR' messages={{}}>
      <BarcodeScannerButton formats={formats} onScan={onScan} />
    </IntlProvider>,
  )

  return onScan
}

const openScanner = async (user: ReturnType<typeof userEvent.setup>) => {
  await user.click(
    screen.getByRole('button', { name: 'Escanear código de barras' }),
  )
}

const waitForDecoding = () =>
  waitFor(() => {
    expect(scannerState.callback).not.toBeNull()
  })

describe('normalizeScannedText', () => {
  it.each([
    ['00000123', '123'],
    ['  0000000042\n', '42'],
    ['0000000000', '0'],
    ['FIC0001', 'FIC0001'],
    ['T-0012', 'T-0012'],
  ])('normalizes %j to %j', (raw, expected) => {
    expect(normalizeScannedText(raw)).toBe(expected)
  })
})

describe('BarcodeScannerButton', () => {
  beforeEach(() => {
    resetScanner()
  })

  it('stops the camera, closes and reports an unpadded scan', async () => {
    const user = userEvent.setup()
    const onScan = renderButton()

    await openScanner(user)
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await waitForDecoding()

    emitScan('00000123')

    expect(scannerState.controls.stop).toHaveBeenCalled()
    expect(onScan).toHaveBeenCalledWith('123')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('looks for Code 39 only by default', async () => {
    const user = userEvent.setup()
    renderButton()

    await openScanner(user)
    await waitForDecoding()

    expect(scannerState.hints?.get(DecodeHintType.POSSIBLE_FORMATS)).toEqual([
      BarcodeFormat.CODE_39,
    ])
  })

  it('looks for the formats it is given', async () => {
    const user = userEvent.setup()
    renderButton([BarcodeFormat.EAN_13])

    await openScanner(user)
    await waitForDecoding()

    expect(scannerState.hints?.get(DecodeHintType.POSSIBLE_FORMATS)).toEqual([
      BarcodeFormat.EAN_13,
    ])
  })

  it('keeps non-numeric scans unchanged', async () => {
    const user = userEvent.setup()
    const onScan = renderButton()

    await openScanner(user)
    await waitForDecoding()
    emitScan('FIC0001')

    expect(onScan).toHaveBeenCalledWith('FIC0001')
  })

  it('stops the camera without scanning when closed', async () => {
    const user = userEvent.setup()
    const onScan = renderButton()

    await openScanner(user)
    await waitForDecoding()
    await user.click(screen.getByRole('button', { name: 'Fechar' }))

    expect(scannerState.controls.stop).toHaveBeenCalled()
    expect(onScan).not.toHaveBeenCalled()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('shows an error when the camera cannot be opened', async () => {
    scannerState.cameraError = new Error('NotAllowedError')
    const user = userEvent.setup()
    renderButton()

    await openScanner(user)

    expect(
      await screen.findByText(/Não foi possível acessar a câmera/),
    ).toBeInTheDocument()
  })
})
