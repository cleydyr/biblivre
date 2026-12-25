import {
  EuiButton,
  EuiFieldSearch,
  EuiFlexGroup,
  EuiFlexItem,
  EuiFormRow,
} from '@elastic/eui'
import { FormattedMessage } from 'react-intl'

import BarcodeScannerButton from '../../components/BarcodeScannerButton'

import type { FC, ReactNode, RefCallback } from 'react'

type Props = {
  label: string
  placeholder: string
  query: string
  isLoading: boolean
  autoFocus?: boolean
  inputRef?: RefCallback<HTMLInputElement>
  /** Extra control shown between the field and the search button. */
  children?: ReactNode
  onQueryChange: (query: string) => void
  onSearch: () => void
  onScan: (text: string) => void
}

/** Search field, scanner and button shared by the reader and holding search. */
const LendingSearchBar: FC<Props> = ({
  label,
  placeholder,
  query,
  isLoading,
  autoFocus = false,
  inputRef,
  children,
  onQueryChange,
  onSearch,
  onScan,
}) => (
  <EuiFlexGroup wrap alignItems='flexEnd' gutterSize='s' responsive={false}>
    <EuiFlexItem css={{ minWidth: 200 }}>
      <EuiFormRow fullWidth label={label}>
        <EuiFieldSearch
          fullWidth
          autoFocus={autoFocus}
          inputRef={inputRef}
          isLoading={isLoading}
          placeholder={placeholder}
          value={query}
          onChange={(event) => onQueryChange(event.target.value)}
          onSearch={onSearch}
        />
      </EuiFormRow>
    </EuiFlexItem>
    <EuiFlexItem grow={false}>
      <BarcodeScannerButton onScan={onScan} />
    </EuiFlexItem>
    {children}
    <EuiFlexItem grow={false}>
      <EuiButton hasAriaDisabled isDisabled={isLoading} onClick={onSearch}>
        {query.trim() === '' ? (
          <FormattedMessage
            defaultMessage='Listar todos'
            id='circulation.lending.page.search.list_all'
          />
        ) : (
          <FormattedMessage
            defaultMessage='Pesquisar'
            id='circulation.lending.page.search.submit'
          />
        )}
      </EuiButton>
    </EuiFlexItem>
  </EuiFlexGroup>
)

export default LendingSearchBar
