import { EuiDescriptionList } from '@elastic/eui'

import { useLegacyTranslator } from '../legacy_translations/context'

import { getIndicatorListItems, getSubfieldListItems } from './lib'

import type { FC } from 'react'

import type {
  MarcDatafield,
  MarcDatafieldValue,
} from '../api-helpers/search/response-types'

type Props = {
  datafield: MarcDatafield
  datafieldValue: MarcDatafieldValue
}

const Datafield: FC<Props> = ({ datafield, datafieldValue }) => {
  const translator = useLegacyTranslator()
  const listItems = [
    ...getIndicatorListItems(translator, datafieldValue, datafield),
    ...getSubfieldListItems(translator, datafieldValue, datafield),
  ]

  return (
    <EuiDescriptionList compressed columnGutterSize='m' listItems={listItems} />
  )
}

export default Datafield
