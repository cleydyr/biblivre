import {
  EuiButton,
  EuiButtonEmpty,
  EuiCallOut,
  EuiFieldText,
  EuiFlexGroup,
  EuiFlexItem,
  EuiHorizontalRule,
  EuiPanel,
  EuiSpacer,
  EuiText,
  EuiTitle,
} from '@elastic/eui'
import { Fragment } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useFineAmountFormat } from '../lib'

import HoldingLendingSummary from './HoldingLendingSummary'
import NextReservationNotice from './NextReservationNotice'

import type { FC, RefObject } from 'react'

import type { LastReturnState } from './useLastReturn'

type Props = {
  lastReturn: LastReturnState
  undoStillAvailable: boolean
  isBusy: boolean
  adjustFineId: number | null
  setAdjustFineId: (id: number | null) => void
  adjustValue: string
  setAdjustValue: (value: string) => void
  onUndo: () => void
  onPayFine: (fineId: number, exempt?: boolean) => void
  onAdjustFine: () => void
  currencySymbol?: string
  /** Lets the page move focus here once the return button is gone. */
  titleRef?: RefObject<HTMLHeadingElement>
  onDismiss?: () => void
}

const LastReturnPanel: FC<Props> = ({
  lastReturn,
  undoStillAvailable,
  isBusy,
  adjustFineId,
  setAdjustFineId,
  adjustValue,
  setAdjustValue,
  onUndo,
  onPayFine,
  onAdjustFine,
  currencySymbol,
  titleRef,
  onDismiss,
}) => {
  const { formatMessage } = useIntl()
  const formatFineAmount = useFineAmountFormat()
  const { holdingLendingBag, nextReservation } = lastReturn
  const fine = holdingLendingBag.lendingFine
  const unpaidFine = fine && !fine.payment

  return (
    <EuiPanel color='success' paddingSize='m'>
      <EuiFlexGroup alignItems='center' justifyContent='spaceBetween'>
        <EuiTitle size='xs'>
          <h2 ref={titleRef} tabIndex={-1}>
            <FormattedMessage
              defaultMessage='Última devolução'
              id='circulation.return.last_return.title'
            />
          </h2>
        </EuiTitle>
        <EuiFlexItem grow={false}>
          <EuiFlexGroup gutterSize='s' responsive={false}>
            {undoStillAvailable && (
              <EuiButtonEmpty
                color='danger'
                disabled={isBusy}
                iconType='undo'
                onClick={onUndo}
              >
                <FormattedMessage
                  defaultMessage='Desfazer'
                  id='circulation.return.undo'
                />
              </EuiButtonEmpty>
            )}
            {onDismiss && (
              <EuiButtonEmpty iconType='cross' onClick={onDismiss}>
                <FormattedMessage
                  defaultMessage='Fechar'
                  id='circulation.return.last_return.dismiss'
                />
              </EuiButtonEmpty>
            )}
          </EuiFlexGroup>
        </EuiFlexItem>
      </EuiFlexGroup>
      <EuiSpacer size='s' />
      <HoldingLendingSummary
        currencySymbol={currencySymbol}
        holdingLendingBag={holdingLendingBag}
      />

      {unpaidFine && (
        <Fragment>
          <EuiHorizontalRule margin='m' />
          <EuiCallOut
            announceOnMount
            actionProps={{
              primary: {
                children: (
                  <FormattedMessage
                    defaultMessage='Pagar'
                    id='circulation.return.fine.pay'
                  />
                ),
                disabled: isBusy,
                onClick: () => onPayFine(fine.id),
              },
              secondary: {
                children: (
                  <FormattedMessage
                    defaultMessage='Dispensar'
                    id='circulation.return.fine.waive'
                  />
                ),
                disabled: isBusy,
                onClick: () => onPayFine(fine.id, true),
              },
            }}
            color='warning'
            text={
              <EuiText size='s'>
                <FormattedMessage
                  defaultMessage='Valor: {value}'
                  id='circulation.return.fine.value'
                  values={{
                    value: formatFineAmount(fine.value, currencySymbol),
                  }}
                />
              </EuiText>
            }
            title={
              <FormattedMessage
                defaultMessage='Multa gerada automaticamente'
                id='circulation.return.fine.auto_created'
              />
            }
          />
          <EuiSpacer size='s' />
          <EuiButtonEmpty
            disabled={isBusy}
            size='s'
            onClick={() => {
              setAdjustFineId(fine.id)
              setAdjustValue(String(fine.value))
            }}
          >
            <FormattedMessage
              defaultMessage='Ajustar'
              id='circulation.return.fine.adjust'
            />
          </EuiButtonEmpty>
          {adjustFineId === fine.id && (
            <Fragment>
              <EuiSpacer size='s' />
              <EuiFlexGroup alignItems='center' gutterSize='s'>
                <EuiFlexItem grow={false}>
                  <EuiFieldText
                    autoFocus
                    compressed
                    aria-label={formatMessage({
                      defaultMessage: 'Novo valor da multa',
                      id: 'circulation.return.fine.adjust_label',
                    })}
                    disabled={isBusy}
                    value={adjustValue}
                    onChange={(event) => setAdjustValue(event.target.value)}
                  />
                </EuiFlexItem>
                <EuiButton disabled={isBusy} size='s' onClick={onAdjustFine}>
                  <FormattedMessage
                    defaultMessage='Salvar valor'
                    id='circulation.return.fine.save_adjust'
                  />
                </EuiButton>
              </EuiFlexGroup>
            </Fragment>
          )}
        </Fragment>
      )}

      {nextReservation && (
        <NextReservationNotice reservation={nextReservation} />
      )}
    </EuiPanel>
  )
}

export default LastReturnPanel
