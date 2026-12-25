import { EuiDescriptionList, EuiPanel } from '@elastic/eui'

import { useUserFields } from '../api-helpers/user-fields/hooks'
import LoadingState from '../components/LoadingState'
import { useLegacyTranslator } from '../legacy_translations/context'
import { when } from '../lib/arrays'

import { formatFieldValueForDisplay } from './circulationUserFormLogic'
import { useCirculationDateFormat } from './lib'

import type { FC } from 'react'

import type { User } from '../api-helpers/circulation/response-types'
import type { EuiDescriptionListItem } from '../components/types'

type Props = {
  user: User
}

const CirculationUserFormTab: FC<Props> = ({ user }) => {
  const translator = useLegacyTranslator()
  const { formatCirculationDateTime } = useCirculationDateFormat()
  const { data: userFields = [], isLoading } = useUserFields()

  if (isLoading) {
    return <LoadingState />
  }

  const userFieldValues = user.fields as Record<string, string>

  const listItems: EuiDescriptionListItem[] = [
    ...userFields.map((field) => ({
      title: translator.getLegacyUserFieldTranslation(field.key),
      description: formatFieldValueForDisplay(
        translator,
        field,
        userFieldValues[field.key],
      ),
    })),
    ...when(user.created).element((created) => ({
      title: translator.getLegacyTranslation('common.created'),
      description: formatCirculationDateTime(created),
    })),
    ...when(
      user.modified && user.modified !== user.created
        ? user.modified
        : undefined,
    ).element((modified) => ({
      title: translator.getLegacyTranslation('common.modified'),
      description: formatCirculationDateTime(modified),
    })),
  ]

  return (
    <EuiPanel hasBorder paddingSize='m'>
      <EuiDescriptionList compressed listItems={listItems} type='column' />
    </EuiPanel>
  )
}

export default CirculationUserFormTab
