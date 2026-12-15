import holdingFormFields from './holdings.json'

import type { CataloguingFormField } from './types'

/**
 * Fields of the holding form, in form order. Built from the same definition
 * the legacy holding form uses (`holding_form_datafields` and
 * `holding_form_subfields`).
 */
export const HOLDING_FORM_FIELDS: CataloguingFormField[] = holdingFormFields
