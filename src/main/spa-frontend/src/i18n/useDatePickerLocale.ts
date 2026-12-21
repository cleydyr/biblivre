import 'moment/locale/es'
// Last, because loading a moment locale also makes it the default one.
import '../moment/locale/pt-br'

import { useIntl } from 'react-intl'

import { getCatalogue } from './locales'

/** The `locale` of an EuiDatePicker in the language of the interface. */
export function useDatePickerLocale(): string {
  return getCatalogue(useIntl().locale).datePickerLocale
}
