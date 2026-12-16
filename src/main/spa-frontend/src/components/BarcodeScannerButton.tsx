import {
  EuiButtonEmpty,
  EuiButtonIcon,
  EuiModal,
  EuiModalBody,
  EuiModalFooter,
  EuiModalHeader,
  EuiModalHeaderTitle,
  EuiSpacer,
  EuiText,
  EuiToolTip,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { BrowserMultiFormatReader } from '@zxing/browser'
import { BarcodeFormat, DecodeHintType } from '@zxing/library'
import { Fragment, useEffect, useRef, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import BarcodeIcon from './icons/BarcodeIcon'
import { normalizeScannedText } from './normalizeScannedText'

import type { IScannerControls } from '@zxing/browser'
import type { FC } from 'react'

type Props = {
  onScan: (text: string) => void
  size?: 's' | 'm'
  /** 'empty' fits the button inside a field's append. */
  display?: 'base' | 'empty'
  /** Turns the decoded text into what onScan receives. */
  normalize?: (text: string) => string
  /**
   * Barcode formats to look for. Fewer formats make each attempt cheaper.
   * Defaults to Code 39, which Biblivre prints on user cards and labels.
   */
  formats?: BarcodeFormat[]
}

const DEFAULT_FORMATS = [BarcodeFormat.CODE_39]

// zxing waits 500 ms after every frame without a barcode by default, which
// skips sharp frames once the camera has focused.
const SCAN_OPTIONS = { delayBetweenScanAttempts: 100 }

// More pixels keep thin bars readable a bit farther from the lens, where
// cameras with fixed or slow focus are sharper.
const VIDEO_CONSTRAINTS: MediaStreamConstraints = {
  video: {
    facingMode: 'environment',
    width: { ideal: 1280 },
    height: { ideal: 720 },
  },
}

const BarcodeScannerButton: FC<Props> = ({
  onScan,
  size = 'm',
  display = 'base',
  normalize = normalizeScannedText,
  formats = DEFAULT_FORMATS,
}) => {
  const { formatMessage } = useIntl()
  const [isOpen, setIsOpen] = useState(false)
  const [cameraError, setCameraError] = useState(false)
  const [videoElement, setVideoElement] = useState<HTMLVideoElement | null>(
    null,
  )
  const modalTitleId = useGeneratedHtmlId()
  const onScanRef = useRef(onScan)
  const normalizeRef = useRef(normalize)
  const formatsRef = useRef(formats)

  useEffect(() => {
    onScanRef.current = onScan
    normalizeRef.current = normalize
    formatsRef.current = formats
  }, [onScan, normalize, formats])

  useEffect(() => {
    if (!isOpen || !videoElement) {
      return
    }

    let controls: IScannerControls | null = null
    let finished = false

    const stop = () => {
      finished = true
      controls?.stop()
    }

    const reader = new BrowserMultiFormatReader(
      new Map([[DecodeHintType.POSSIBLE_FORMATS, formatsRef.current]]),
      SCAN_OPTIONS,
    )
    reader
      .decodeFromConstraints(
        VIDEO_CONSTRAINTS,
        videoElement,
        (result, _error, callbackControls) => {
          controls = callbackControls
          // The error argument fires on every frame without a barcode.
          if (result && !finished) {
            stop()
            setIsOpen(false)
            onScanRef.current(normalizeRef.current(result.getText()))
          }
        },
      )
      .then((resolvedControls) => {
        controls = resolvedControls
        if (finished) {
          resolvedControls.stop()
        }
      })
      .catch(() => {
        if (!finished) {
          setCameraError(true)
        }
      })

    return stop
  }, [isOpen, videoElement])

  const open = () => {
    setCameraError(false)
    setIsOpen(true)
  }

  const close = () => setIsOpen(false)

  const label = formatMessage({
    defaultMessage: 'Escanear código de barras',
    id: 'circulation.scan.button',
  })

  return (
    <Fragment>
      <EuiToolTip disableScreenReaderOutput content={label}>
        <EuiButtonIcon
          aria-label={label}
          display={display}
          iconType={BarcodeIcon}
          size={size}
          onClick={open}
        />
      </EuiToolTip>
      {isOpen ? (
        <EuiModal aria-labelledby={modalTitleId} onClose={close}>
          <EuiModalHeader>
            <EuiModalHeaderTitle id={modalTitleId}>
              <FormattedMessage
                defaultMessage='Escanear código de barras'
                id='circulation.scan.modal.title'
              />
            </EuiModalHeaderTitle>
          </EuiModalHeader>
          <EuiModalBody>
            {cameraError ? (
              <EuiText color='danger' size='s'>
                <p>
                  <FormattedMessage
                    defaultMessage='Não foi possível acessar a câmera. Verifique as permissões do navegador.'
                    id='circulation.scan.error.camera'
                  />
                </p>
              </EuiText>
            ) : (
              <Fragment>
                <video
                  ref={setVideoElement}
                  muted
                  playsInline
                  style={{ width: '100%' }}
                />
                <EuiSpacer size='s' />
                <EuiText color='subdued' size='s'>
                  <p>
                    <FormattedMessage
                      defaultMessage='Aponte o código de barras para a câmera'
                      id='circulation.scan.modal.hint'
                    />
                  </p>
                </EuiText>
              </Fragment>
            )}
          </EuiModalBody>
          <EuiModalFooter>
            <EuiButtonEmpty onClick={close}>
              <FormattedMessage
                defaultMessage='Fechar'
                id='circulation.scan.modal.close'
              />
            </EuiButtonEmpty>
          </EuiModalFooter>
        </EuiModal>
      ) : null}
    </Fragment>
  )
}

export default BarcodeScannerButton
