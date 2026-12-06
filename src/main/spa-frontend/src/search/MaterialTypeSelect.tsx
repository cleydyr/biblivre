import { EuiFormRow } from '@elastic/eui'
import { FormattedMessage } from 'react-intl'

import TypedEuiSelect from '../components/TypedEuiSelect'

import { getMaterialOptions } from './materialTypeOptions'

import type { FC } from 'react'

import type { BibliographicMaterial } from '../api-helpers/search/types'

type Props = {
  value: BibliographicMaterial
  onChange: (materialType: BibliographicMaterial) => void
}

const MaterialTypeSelect: FC<Props> = ({ value, onChange }) => {
  return (
    <EuiFormRow
      label={
        <FormattedMessage
          defaultMessage='Tipo de material'
          id='search.bibliographic.material_type'
        />
      }
    >
      <TypedEuiSelect<BibliographicMaterial>
        compressed
        options={getMaterialOptions()}
        value={value}
        onChange={(e) => onChange(e.target.value)}
      />
    </EuiFormRow>
  )
}

export default MaterialTypeSelect
