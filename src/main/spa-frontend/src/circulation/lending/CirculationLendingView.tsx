import {
  EuiFlexGroup,
  EuiFlexItem,
  EuiScreenReaderLive,
  EuiSpacer,
} from '@elastic/eui'
import { Fragment, useEffect, useState } from 'react'

import LastReturnPanel from '../return/LastReturnPanel'

import HoldingColumn from './HoldingColumn'
import ReaderColumn from './ReaderColumn'

import type { FC } from 'react'

import type { CirculationLendingState } from './useCirculationLending'

// Columns stack when the content area cannot fit two of them.
const COLUMN_CSS = { minWidth: 'min(360px, 100%)' }

type Props = CirculationLendingState & {
  /** Reference date for late-day calculations; defaults to page load. */
  now?: Date
}

const CirculationLendingView: FC<Props> = ({
  now: fixedNow,
  readerSearch,
  readerNavigation,
  lastReturnPanel,
  lastReturnTitleRef,
  announcement,
  currencySymbol,
  holdingSearch,
  reader,
  userType,
  pendingFines,
  blockReason,
  receiptCount,
  isMutating,
  onSelectReader,
  onClearReader,
  onLend,
  onRenew,
  onReturn,
  onPrintReceipt,
}) => {
  const [now] = useState(() => fixedNow ?? new Date())
  const returnedLendingId =
    lastReturnPanel?.lastReturn.holdingLendingBag.lending?.id

  // The button that returned the holding is gone by now.
  useEffect(() => {
    if (returnedLendingId !== undefined) {
      lastReturnTitleRef.current?.focus()
    }
  }, [returnedLendingId, lastReturnTitleRef])

  return (
    <Fragment>
      <EuiScreenReaderLive>{announcement}</EuiScreenReaderLive>
      {lastReturnPanel && (
        <Fragment>
          <LastReturnPanel
            {...lastReturnPanel}
            currencySymbol={currencySymbol}
            titleRef={lastReturnTitleRef}
          />
          <EuiSpacer size='l' />
        </Fragment>
      )}
      <EuiFlexGroup wrap alignItems='flexStart' gutterSize='l'>
        <EuiFlexItem css={COLUMN_CSS}>
          <ReaderColumn
            blockReason={blockReason}
            currencySymbol={currencySymbol}
            isMutating={isMutating}
            now={now}
            pendingFines={pendingFines}
            reader={reader}
            readerNavigation={readerNavigation}
            readerSearch={readerSearch}
            receiptCount={receiptCount}
            userType={userType}
            onClear={onClearReader}
            onPrintReceipt={() => void onPrintReceipt()}
            onRenew={(bag) => void onRenew(bag)}
            onReturn={(bag) => void onReturn(bag)}
            onSelect={onSelectReader}
          />
        </EuiFlexItem>
        <EuiFlexItem css={COLUMN_CSS}>
          <HoldingColumn
            blockReason={blockReason}
            currencySymbol={currencySymbol}
            holdingSearch={holdingSearch}
            // A search may lend on its own and replaces these results.
            isMutating={isMutating || holdingSearch.isLoading}
            now={now}
            reader={reader}
            onLend={(bag) => void onLend(bag)}
            onRenew={(bag) => void onRenew(bag)}
            onReturn={(bag) => void onReturn(bag)}
          />
        </EuiFlexItem>
      </EuiFlexGroup>
    </Fragment>
  )
}

export default CirculationLendingView
